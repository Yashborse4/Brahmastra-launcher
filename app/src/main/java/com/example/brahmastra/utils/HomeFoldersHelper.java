package com.example.brahmastra.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java helper for managing app folders (no Android dependencies so it is JVM unit-testable).
 * Encodes folders as simple line-delimited records: {@code folderName\tpkg1,pkg2,pkg3}.
 */
public final class HomeFoldersHelper {

    private static final String ENTRY_SEP = "\n";
    private static final String NAME_PKG_SEP = "\t";
    private static final String PKG_SEP = ",";

    private HomeFoldersHelper() {
    }

    @NonNull
    public static Map<String, List<String>> parse(@Nullable String raw) {
        Map<String, List<String>> folders = new LinkedHashMap<>();
        if (raw == null || raw.trim().isEmpty()) {
            return folders;
        }
        for (String line : raw.split(ENTRY_SEP)) {
            if (line == null || line.trim().isEmpty()) {
                continue;
            }
            int tabIdx = line.indexOf(NAME_PKG_SEP);
            if (tabIdx <= 0) {
                continue;
            }
            String name = sanitizeName(line.substring(0, tabIdx));
            if (name.isEmpty()) {
                continue;
            }
            List<String> pkgs = folders.computeIfAbsent(name, k -> new ArrayList<>());
            String rest = line.substring(tabIdx + 1);
            for (String token : rest.split(PKG_SEP)) {
                String pkg = token.trim();
                if (!pkg.isEmpty() && !pkgs.contains(pkg)) {
                    pkgs.add(pkg);
                }
            }
        }
        return folders;
    }

    @NonNull
    public static String serialize(@NonNull Map<String, List<String>> folders) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<String>> entry : folders.entrySet()) {
            String name = sanitizeName(entry.getKey());
            if (name.isEmpty()) {
                continue;
            }
            List<String> pkgs = entry.getValue();
            if (pkgs == null || pkgs.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(ENTRY_SEP);
            }
            sb.append(name).append(NAME_PKG_SEP);
            for (int i = 0; i < pkgs.size(); i++) {
                if (i > 0) {
                    sb.append(PKG_SEP);
                }
                sb.append(pkgs.get(i).trim());
            }
        }
        return sb.toString();
    }

    @NonNull
    public static Map<String, List<String>> addAppToFolder(
            @NonNull Map<String, List<String>> folders,
            @NonNull String folderName,
            @NonNull String packageName) {
        Map<String, List<String>> copy = copy(folders);
        String cleanName = sanitizeName(folderName);
        String cleanPkg = packageName.trim();
        if (cleanName.isEmpty() || cleanPkg.isEmpty()) {
            return copy;
        }
        // Remove package from any previous folder so membership stays unique
        for (List<String> list : copy.values()) {
            list.remove(cleanPkg);
        }
        copy.entrySet().removeIf(e -> e.getValue().isEmpty());
        List<String> target = copy.computeIfAbsent(cleanName, k -> new ArrayList<>());
        if (!target.contains(cleanPkg)) {
            target.add(cleanPkg);
        }
        return copy;
    }

    @NonNull
    public static Map<String, List<String>> removeAppFromFolders(
            @NonNull Map<String, List<String>> folders,
            @NonNull String packageName) {
        Map<String, List<String>> copy = copy(folders);
        String cleanPkg = packageName.trim();
        if (cleanPkg.isEmpty()) {
            return copy;
        }
        for (List<String> list : copy.values()) {
            list.remove(cleanPkg);
        }
        copy.entrySet().removeIf(e -> e.getValue().isEmpty());
        return copy;
    }

    @Nullable
    public static String findFolderForApp(
            @NonNull Map<String, List<String>> folders,
            @NonNull String packageName) {
        String cleanPkg = packageName.trim();
        for (Map.Entry<String, List<String>> entry : folders.entrySet()) {
            if (entry.getValue().contains(cleanPkg)) {
                return entry.getKey();
            }
        }
        return null;
    }

    @NonNull
    public static Map<String, List<String>> renameFolder(
            @NonNull Map<String, List<String>> folders,
            @NonNull String oldName,
            @NonNull String newName) {
        Map<String, List<String>> copy = copy(folders);
        String cleanOld = sanitizeName(oldName);
        String cleanNew = sanitizeName(newName);
        if (cleanOld.isEmpty() || cleanNew.isEmpty() || cleanOld.equals(cleanNew)) {
            return copy;
        }
        List<String> moved = copy.remove(cleanOld);
        if (moved == null || moved.isEmpty()) {
            return copy;
        }
        List<String> dest = copy.computeIfAbsent(cleanNew, k -> new ArrayList<>());
        for (String pkg : moved) {
            if (!dest.contains(pkg)) {
                dest.add(pkg);
            }
        }
        return copy;
    }

    @NonNull
    public static Map<String, List<String>> autoOrganize(@NonNull Map<String, String> packageToLabel) {
        Map<String, List<String>> buckets = new LinkedHashMap<>();
        String[] order = {
                "Communication",
                "Media & Camera",
                "Productivity",
                "Social & News",
                "Navigation & Travel",
                "Shopping & Finance",
                "System & Tools",
                "Other"
        };
        for (String name : order) {
            buckets.put(name, new ArrayList<>());
        }
        for (Map.Entry<String, String> entry : packageToLabel.entrySet()) {
            String pkg = entry.getKey() != null ? entry.getKey().trim() : "";
            if (pkg.isEmpty()) {
                continue;
            }
            String label = entry.getValue() != null ? entry.getValue() : "";
            String category = categorizeApp(pkg, label);
            List<String> list = buckets.computeIfAbsent(category, k -> new ArrayList<>());
            if (!list.contains(pkg)) {
                list.add(pkg);
            }
        }
        // Drop empty buckets; keep "Other" only if it has apps
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : buckets.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    @NonNull
    public static String categorizeApp(@NonNull String packageName, @NonNull String label) {
        String text = (packageName + " " + label).toLowerCase(java.util.Locale.ROOT);
        // Check more-specific brand/system tokens before generic substrings ("chat" vs "snapchat", "store" vs "play store")
        if (containsAny(text, "play store", "vending", "settings", "browser", "chrome",
                "firefox", "edge", "brave", "security", "admin", "tool", "utility",
                "cleaner", "brahmastra", "launcher")) {
            return "System & Tools";
        }
        if (containsAny(text, "instagram", "facebook", "twitter", "reddit", "linkedin",
                "snapchat", "tiktok", "news", "medium", "pinterest", "social")) {
            return "Social & News";
        }
        if (containsAny(text, "dialer", "phone", "call", "sms", "mms", "message", "messaging",
                "whatsapp", "telegram", "signal", "mail", "gmail", "outlook", "contact",
                "chat", "meet", "zoom", "slack", "teams")) {
            return "Communication";
        }
        if (containsAny(text, "camera", "photo", "gallery", "video", "music", "spotify",
                "youtube", "netflix", "prime", "vlc", "audio", "radio", "recorder", "podcast",
                "media", "movie", "player")) {
            return "Media & Camera";
        }
        if (containsAny(text, "calendar", "clock", "alarm", "note", "keep", "todo", "task",
                "docs", "sheet", "slide", "drive", "pdf", "office", "file", "calculator",
                "translate", "word", "excel", "desk")) {
            return "Productivity";
        }
        if (containsAny(text, "maps", "map", "uber", "ola", "lyft", "waze", "transit",
                "flight", "hotel", "travel", "compass", "gps", "navigation", "metro")) {
            return "Navigation & Travel";
        }
        if (containsAny(text, "pay", "bank", "wallet", "amazon", "flipkart", "shop", "store",
                "upi", "gpay", "paytm", "phonepe", "finance", "money", "myntra", "swiggy", "zomato")) {
            return "Shopping & Finance";
        }
        return "Other";
    }

    private static boolean containsAny(@NonNull String haystack, @NonNull String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    public static Map<String, List<String>> copy(@NonNull Map<String, List<String>> src) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : src.entrySet()) {
            out.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return out;
    }

    @NonNull
    private static String sanitizeName(@Nullable String name) {
        if (name == null) {
            return "";
        }
        return name.replace(ENTRY_SEP, " ").replace(NAME_PKG_SEP, " ").trim();
    }
}
