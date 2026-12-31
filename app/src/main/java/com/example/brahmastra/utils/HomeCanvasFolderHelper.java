package com.example.brahmastra.utils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure JVM-testable helper for drag-to-create Home screen folders.
 * Each folder is placed on a Home page as a canonical token {@code folder:<id>}.
 *
 * Encoded format: one line per folder as {@code id\tname\tpkg1,pkg2,pkg3}.
 */
public final class HomeCanvasFolderHelper {

    public static final String FOLDER_PREFIX = "folder:";
    private static final String LINE_SEP = "\n";
    private static final String FIELD_SEP = "\t";
    private static final String PKG_SEP = ",";

    public static final class FolderRecord {
        public final String id;
        public String name;
        public final List<String> packages;

        public FolderRecord(String id, String name, List<String> packages) {
            this.id = id;
            this.name = sanitize(name);
            this.packages = packages != null ? new ArrayList<>(packages) : new ArrayList<>();
        }
    }

    private HomeCanvasFolderHelper() {
    }

    public static boolean isFolderKey(String key) {
        return key != null && key.startsWith(FOLDER_PREFIX) && key.length() > FOLDER_PREFIX.length();
    }

    public static String makeFolderKey(String folderId) {
        return FOLDER_PREFIX + folderId.trim();
    }

    public static String parseFolderId(String key) {
        if (!isFolderKey(key)) {
            return null;
        }
        String id = key.substring(FOLDER_PREFIX.length()).trim();
        return id.isEmpty() ? null : id;
    }

    public static Map<String, FolderRecord> decode(String raw) {
        Map<String, FolderRecord> result = new LinkedHashMap<>();
        if (raw == null || raw.trim().isEmpty()) {
            return result;
        }
        for (String line : raw.split(LINE_SEP)) {
            if (line == null || line.trim().isEmpty()) {
                continue;
            }
            String[] parts = line.split(FIELD_SEP, -1);
            if (parts.length < 3) {
                continue;
            }
            String id = sanitize(parts[0]);
            if (id.isEmpty()) {
                continue;
            }
            String name = sanitize(parts[1]);
            if (name.isEmpty()) {
                name = "Folder";
            }
            List<String> pkgs = new ArrayList<>();
            if (!parts[2].isEmpty()) {
                for (String token : parts[2].split(PKG_SEP)) {
                    String trimmed = token.trim();
                    if (!trimmed.isEmpty() && !pkgs.contains(trimmed)) {
                        pkgs.add(trimmed);
                    }
                }
            }
            result.put(id, new FolderRecord(id, name, pkgs));
        }
        return result;
    }

    public static String encode(Map<String, FolderRecord> folders) {
        if (folders == null || folders.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (FolderRecord rec : folders.values()) {
            if (rec == null || rec.id == null || rec.id.trim().isEmpty() || rec.packages.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(LINE_SEP);
            }
            String safeName = sanitize(rec.name);
            if (safeName.isEmpty()) {
                safeName = "Folder";
            }
            sb.append(sanitize(rec.id))
                    .append(FIELD_SEP)
                    .append(safeName)
                    .append(FIELD_SEP);
            for (int i = 0; i < rec.packages.size(); i++) {
                if (i > 0) {
                    sb.append(PKG_SEP);
                }
                sb.append(rec.packages.get(i));
            }
        }
        return sb.toString();
    }

    /**
     * Creates a new unique folder containing {@code pkgA} and {@code pkgB}.
     *
     * @return the newly generated folder ID.
     */
    public static String createFolderWithApps(
            Map<String, FolderRecord> folders,
            String name,
            String pkgA,
            String pkgB) {
        int counter = 1;
        while (folders.containsKey("f_" + counter)) {
            counter++;
        }
        String id = "f_" + counter;
        List<String> pkgs = new ArrayList<>();
        if (pkgA != null && !pkgA.trim().isEmpty()) {
            pkgs.add(pkgA.trim());
        }
        if (pkgB != null && !pkgB.trim().isEmpty() && !pkgs.contains(pkgB.trim())) {
            pkgs.add(pkgB.trim());
        }
        String safeName = sanitize(name);
        if (safeName.isEmpty()) {
            safeName = "Folder";
        }
        folders.put(id, new FolderRecord(id, safeName, pkgs));
        return id;
    }

    public static boolean addAppToFolder(Map<String, FolderRecord> folders, String folderId, String pkg) {
        if (folders == null || folderId == null || pkg == null || pkg.trim().isEmpty()) {
            return false;
        }
        FolderRecord rec = folders.get(folderId);
        if (rec == null) {
            return false;
        }
        String trimmed = pkg.trim();
        if (!rec.packages.contains(trimmed)) {
            rec.packages.add(trimmed);
            return true;
        }
        return false;
    }

    /**
     * Removes {@code pkg} from the specified folder. If fewer than 1 app remains, deletes the folder.
     */
    public static void removeAppFromFolder(Map<String, FolderRecord> folders, String folderId, String pkg) {
        if (folders == null || folderId == null || pkg == null) {
            return;
        }
        FolderRecord rec = folders.get(folderId);
        if (rec == null) {
            return;
        }
        rec.packages.remove(pkg.trim());
        if (rec.packages.isEmpty()) {
            folders.remove(folderId);
        }
    }

    public static void removeAppFromAllFolders(Map<String, FolderRecord> folders, String pkg) {
        if (folders == null || pkg == null) {
            return;
        }
        List<String> toRemove = new ArrayList<>();
        String trimmed = pkg.trim();
        for (Map.Entry<String, FolderRecord> entry : folders.entrySet()) {
            FolderRecord rec = entry.getValue();
            rec.packages.remove(trimmed);
            if (rec.packages.isEmpty()) {
                toRemove.add(entry.getKey());
            }
        }
        for (String id : toRemove) {
            folders.remove(id);
        }
    }

    public static boolean renameFolder(Map<String, FolderRecord> folders, String folderId, String newName) {
        if (folders == null || folderId == null) {
            return false;
        }
        FolderRecord rec = folders.get(folderId);
        String safe = sanitize(newName);
        if (rec == null || safe.isEmpty()) {
            return false;
        }
        rec.name = safe;
        return true;
    }

    private static String sanitize(String input) {
        if (input == null) {
            return "";
        }
        return input.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }
}
