package com.example.brahmastra.utils;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.models.AppInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lightweight in-process tracker for app launch frequency and recency.
 * Persists counts via {@link LauncherPreferences} and strictly filters
 * suggested results through {@link AppConfig#isAppAllowed}.
 */
public final class AppUsageTracker {

    private static final long HALF_LIFE_MS = 7L * 24L * 60L * 60L * 1000L; // 7 days

    private static final class UsageRecord {
        int count;
        long lastUsedMs;

        UsageRecord(int count, long lastUsedMs) {
            this.count = count;
            this.lastUsedMs = lastUsedMs;
        }
    }

    private AppUsageTracker() {
    }

    public static void recordLaunch(@Nullable Context context, @Nullable String packageName) {
        if (context == null || TextUtils.isEmpty(packageName)) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (!AppConfig.isAppAllowed(appCtx, packageName)) {
            return;
        }
        Map<String, UsageRecord> map = loadMap(appCtx);
        UsageRecord existing = map.get(packageName);
        long now = System.currentTimeMillis();
        if (existing == null) {
            map.put(packageName, new UsageRecord(1, now));
        } else {
            existing.count += 1;
            existing.lastUsedMs = now;
        }
        saveMap(appCtx, map);
    }

    public static int getLaunchCount(@Nullable Context context, @Nullable String packageName) {
        if (context == null || TextUtils.isEmpty(packageName)) {
            return 0;
        }
        UsageRecord record = loadMap(context.getApplicationContext()).get(packageName);
        return record != null ? record.count : 0;
    }

    /**
     * Returns up to {@code maxCount} suggested apps filtered strictly against
     * {@link AppConfig#isAppAllowed} and {@code allowedApps}.
     */
    @NonNull
    public static List<AppInfo> getSuggestedApps(
            @Nullable Context context,
            @Nullable List<AppInfo> allowedApps,
            int maxCount) {
        List<AppInfo> result = new ArrayList<>();
        if (context == null || allowedApps == null || allowedApps.isEmpty() || maxCount <= 0) {
            return result;
        }
        Context appCtx = context.getApplicationContext();
        Map<String, UsageRecord> usageMap = loadMap(appCtx);
        long now = System.currentTimeMillis();

        List<AppInfo> validApps = new ArrayList<>();
        for (AppInfo app : allowedApps) {
            if (app != null && AppConfig.isAppAllowed(appCtx, app.getPackageName())) {
                validApps.add(app);
            }
        }
        if (validApps.isEmpty()) {
            return result;
        }

        List<AppInfo> scored = new ArrayList<>();
        Map<String, Double> scoreByPkg = new HashMap<>();
        for (AppInfo app : validApps) {
            UsageRecord rec = usageMap.get(app.getPackageName());
            if (rec != null && rec.count > 0) {
                long ageMs = Math.max(0L, now - rec.lastUsedMs);
                double decay = Math.pow(0.5, (double) ageMs / HALF_LIFE_MS);
                double score = rec.count * (0.35 + 0.65 * decay);
                scoreByPkg.put(app.getPackageName(), score);
                scored.add(app);
            }
        }

        Collections.sort(scored, (a, b) -> Double.compare(
                scoreByPkg.getOrDefault(b.getPackageName(), 0.0),
                scoreByPkg.getOrDefault(a.getPackageName(), 0.0)
        ));

        Set<String> added = new HashSet<>();
        for (AppInfo app : scored) {
            if (result.size() >= maxCount) {
                break;
            }
            if (added.add(app.getPackageName())) {
                result.add(app);
            }
        }

        if (result.size() < maxCount) {
            for (AppInfo app : validApps) {
                if (result.size() >= maxCount) {
                    break;
                }
                if (added.add(app.getPackageName())) {
                    result.add(app);
                }
            }
        }

        return result;
    }

    public static void clearUsage(@Nullable Context context) {
        if (context == null) {
            return;
        }
        LauncherPreferences.getInstance(context.getApplicationContext()).setAppUsageRaw("");
    }

    private static Map<String, UsageRecord> loadMap(@NonNull Context context) {
        String raw = LauncherPreferences.getInstance(context).getAppUsageRaw();
        Map<String, UsageRecord> map = new HashMap<>();
        if (TextUtils.isEmpty(raw)) {
            return map;
        }
        String[] entries = raw.split(",");
        for (String entry : entries) {
            if (TextUtils.isEmpty(entry)) {
                continue;
            }
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq >= entry.length() - 1) {
                continue;
            }
            String pkg = entry.substring(0, eq).trim();
            String val = entry.substring(eq + 1).trim();
            int colon = val.indexOf(':');
            try {
                if (colon > 0) {
                    int count = Integer.parseInt(val.substring(0, colon));
                    long ts = Long.parseLong(val.substring(colon + 1));
                    map.put(pkg, new UsageRecord(count, ts));
                } else {
                    int count = Integer.parseInt(val);
                    map.put(pkg, new UsageRecord(count, System.currentTimeMillis()));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return map;
    }

    private static void saveMap(@NonNull Context context, @NonNull Map<String, UsageRecord> map) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, UsageRecord> e : map.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append(e.getKey())
                    .append('=')
                    .append(e.getValue().count)
                    .append(':')
                    .append(e.getValue().lastUsedMs);
        }
        LauncherPreferences.getInstance(context).setAppUsageRaw(sb.toString());
    }
}
