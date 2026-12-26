package com.example.brahmastra.repositories;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteCantOpenDatabaseException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.os.Environment;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.LoginResult;
import com.example.brahmastra.utils.SecureCredentialManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Repository handling SQLite employee database discovery, table probing,
 * credential verification, and standard Java file-I/O database imports.
 */
public final class AuthRepository {

    private static final String TAG = "AuthRepository";

    public static final String[] POSSIBLE_DB_NAMES = {
            "Su.db",                    // Main Su database
            "AeroPara.db",              // AeroPara database
            "wireharness.db",           // Wire harness database
            "manufacturing.db",         // Manufacturing database
            "PoDocumentview.db",        // PO Document view database
            "Petrol.db"
    };

    public static final String DB_DIR = "App";
    public static final String DB_SUBDIR = "AeroPara";

    public static final String[] POSSIBLE_TABLE_NAMES = {
            "looms_user", "irs_employees", "login_user"
    };

    private static final String COL_ID = "PBNumber";
    private static final String COL_PASSWORD = "Password";
    private static final String COL_ROLE = "Role";
    private static final String COL_EMP_NAME = "EmpName";
    private static final String ROLE_USER = "user";

    private static String cachedDbName = null;
    private static String cachedTableName = null;

    public static final class DbImportResult {
        public final boolean success;
        public final long bytesCopied;
        @NonNull public final String message;
        @NonNull public final String debugDetail;

        public DbImportResult(boolean success, long bytesCopied, @NonNull String message, @NonNull String debugDetail) {
            this.success = success;
            this.bytesCopied = bytesCopied;
            this.message = message;
            this.debugDetail = debugDetail;
        }
    }

    private AuthRepository() {
    }

    /**
     * Checks the username (numeric PB Number) and password against the local employee SQLite database.
     */
    @NonNull
    public static LoginResult checkDatabaseCredentials(@NonNull Context context,
                                                       @Nullable String inputPBNumber,
                                                       @Nullable String inputPassword) {
        Context appCtx = context.getApplicationContext();
        Log.d(TAG, "Checking credentials for PB: " + inputPBNumber);

        if (inputPBNumber == null || inputPassword == null) {
            Log.e(TAG, "Null credentials provided");
            return new LoginResult(false, false, "", "Please enter valid credentials", true);
        }

        int pbNumberInt;
        try {
            pbNumberInt = Integer.parseInt(inputPBNumber.trim());
        } catch (NumberFormatException e) {
            Log.e(TAG, "Invalid PB Number format: " + inputPBNumber, e);
            return new LoginResult(false, false, "", "Invalid PB Number format - Please enter a valid numeric ID", true);
        } catch (Exception e) {
            Log.e(TAG, "Error parsing PB Number: " + inputPBNumber, e);
            return new LoginResult(false, false, "", "Error processing credentials", true);
        }

        File dbFile;
        try {
            dbFile = getDatabaseFile(appCtx);
        } catch (Exception e) {
            Log.e(TAG, "Error getting database file", e);
            return new LoginResult(false, false, "", "Error accessing database file", true);
        }

        if (dbFile == null) {
            Log.e(TAG, "Database file not found");
            return new LoginResult(false, false, "",
                    "Database file not found. Please ensure one of the supported database files is in the correct location.",
                    true);
        }

        String detectedDbName = "unknown";
        try {
            String found = detectAvailableDatabase(appCtx);
            if (found != null) {
                detectedDbName = found;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error detecting database name", e);
        }

        String detectedTableName = null;
        try {
            detectedTableName = detectAvailableTable(dbFile);
        } catch (Exception e) {
            Log.e(TAG, "Error detecting table name", e);
        }

        if (detectedTableName == null) {
            Log.e(TAG, "No valid table found in database");
            return new LoginResult(false, false, "",
                    "Database table not found. Please ensure the database contains either 'looms_user' or 'irs_employees' or 'login_user' table.",
                    true);
        }

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            if (!dbFile.exists()) {
                Log.e(TAG, "Database file does not exist: " + dbFile.getAbsolutePath());
                return new LoginResult(false, false, "", "Database file not found at expected location.", true);
            }
            if (!dbFile.canRead()) {
                Log.e(TAG, "Database file is not readable: " + dbFile.getAbsolutePath());
                return new LoginResult(false, false, "", "Database file is not readable. Check file permissions.", true);
            }
            if (dbFile.length() == 0) {
                Log.e(TAG, "Database file is empty: " + dbFile.getAbsolutePath());
                return new LoginResult(false, false, "", "Database file is empty or corrupted.", true);
            }

            db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
            if (db == null) {
                Log.e(TAG, "Failed to open database - db object is null");
                return new LoginResult(false, false, "", "Cannot open database file.", true);
            }

            String query = "SELECT " + COL_ROLE + ", " + COL_EMP_NAME + ", " + COL_PASSWORD
                    + " FROM " + detectedTableName
                    + " WHERE " + COL_ID + " = ?";

            Log.d(TAG, "Using table: " + detectedTableName + " for login query");
            cursor = db.rawQuery(query, new String[]{String.valueOf(pbNumberInt)});
            if (cursor == null) {
                Log.e(TAG, "Query returned null cursor");
                return new LoginResult(false, false, "", "Database query failed", true);
            }

            Log.d(TAG, "Executed query for user: " + pbNumberInt + ". Found " + cursor.getCount() + " records.");

            while (cursor.moveToNext()) {
                int pwdIdx = cursor.getColumnIndex(COL_PASSWORD);
                String storedPwd = pwdIdx >= 0 ? cursor.getString(pwdIdx) : null;
                if (!SecureCredentialManager.verifyStoredPassword(storedPwd, inputPassword)) {
                    continue;
                }

                int roleIdx = cursor.getColumnIndex(COL_ROLE);
                int nameIdx = cursor.getColumnIndex(COL_EMP_NAME);
                String role = ROLE_USER;
                String name = "";

                try {
                    if (roleIdx >= 0) {
                        role = cursor.getString(roleIdx);
                        if (role == null) role = ROLE_USER;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Error reading role column", e);
                }

                try {
                    if (nameIdx >= 0) {
                        name = cursor.getString(nameIdx);
                        if (name == null) name = "";
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Error reading name column", e);
                }

                Log.d(TAG, "Login successful from DB - Role: " + role + ", Name: " + name);
                return new LoginResult(true, false, name, role); // isAdmin is always false for DB login
            }

            Log.w(TAG, "Invalid credentials in DB for user: " + pbNumberInt);
            return new LoginResult(false, false, "", "Invalid credentials - Please check your ID and password", true);
        } catch (SQLiteCantOpenDatabaseException coe) {
            Log.e(TAG, "Cannot open database " + detectedDbName + ": " + coe.getMessage(), coe);
            return new LoginResult(false, false, "", "Cannot open database file. It might be corrupt or inaccessible.", true);
        } catch (SQLiteException sqle) {
            Log.e(TAG, "SQLiteException accessing " + detectedDbName + ": " + sqle.getMessage(), sqle);
            return new LoginResult(false, false, "", "Database error: " + sqle.getMessage(), true);
        } catch (IllegalStateException ise) {
            Log.e(TAG, "IllegalStateException during database access: " + ise.getMessage(), ise);
            return new LoginResult(false, false, "", "Database is in an invalid state.", true);
        } catch (Exception e) {
            Log.e(TAG, "Unexpected exception accessing " + detectedDbName + ": " + e.getMessage(), e);
            return new LoginResult(false, false, "", "An unexpected error occurred during login.", true);
        } finally {
            try {
                if (cursor != null && !cursor.isClosed()) {
                    cursor.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing cursor", e);
            }
            try {
                if (db != null && db.isOpen()) {
                    db.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing database", e);
            }
            Log.d(TAG, "Database resources cleanup complete.");
        }
    }

    /**
     * Detects which table exists in the given SQLite database file.
     */
    @Nullable
    public static synchronized String detectAvailableTable(@Nullable File dbFile) {
        if (cachedTableName != null) {
            return cachedTableName;
        }
        if (dbFile == null || !dbFile.exists() || !dbFile.canRead() || dbFile.length() == 0) {
            return null;
        }

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
            if (db == null) {
                Log.e(TAG, "Failed to open database - db object is null");
                return null;
            }

            for (String tableName : POSSIBLE_TABLE_NAMES) {
                if (tableName == null || tableName.trim().isEmpty()) {
                    continue;
                }
                try {
                    cursor = db.rawQuery(
                            "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                            new String[]{tableName}
                    );
                    if (cursor != null && cursor.getCount() > 0) {
                        Log.d(TAG, "Found table: " + tableName + " in database: " + dbFile.getAbsolutePath());
                        cachedTableName = tableName;
                        return tableName;
                    }
                } catch (SQLiteException se) {
                    Log.w(TAG, "SQLiteException checking table " + tableName + ": " + se.getMessage());
                } catch (Exception e) {
                    Log.w(TAG, "Error checking table " + tableName + ": " + e.getMessage());
                } finally {
                    try {
                        if (cursor != null && !cursor.isClosed()) {
                            cursor.close();
                            cursor = null;
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "Error closing cursor for table " + tableName, e);
                    }
                }
            }
            Log.w(TAG, "No valid table found from possible options: " + Arrays.toString(POSSIBLE_TABLE_NAMES));
            return null;
        } catch (SQLiteCantOpenDatabaseException coe) {
            Log.e(TAG, "Cannot open database for table detection: " + coe.getMessage(), coe);
            return null;
        } catch (SQLiteException se) {
            Log.e(TAG, "SQLite error detecting table: " + se.getMessage(), se);
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error detecting available table: " + e.getMessage(), e);
            return null;
        } finally {
            try {
                if (cursor != null && !cursor.isClosed()) {
                    cursor.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing cursor during cleanup", e);
            }
            try {
                if (db != null && db.isOpen()) {
                    db.close();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error closing database during table detection", e);
            }
        }
    }

    /**
     * Detects which supported database file is available across priority directories.
     */
    @Nullable
    public static synchronized String detectAvailableDatabase(@NonNull Context context) {
        if (cachedDbName != null) {
            return cachedDbName;
        }
        Context appCtx = context.getApplicationContext();
        try {
            List<String> possibleBasePaths = new ArrayList<>();
            possibleBasePaths.add("/storage/emulated/0/Download/App");

            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File appDir = new File(downloadsDir, DB_DIR);
            File aeroParaDir = new File(appDir, DB_SUBDIR);

            possibleBasePaths.add(appDir.getAbsolutePath());
            possibleBasePaths.add(aeroParaDir.getAbsolutePath());
            possibleBasePaths.add(downloadsDir.getAbsolutePath());
            possibleBasePaths.add("/storage/emulated/0/Download");
            possibleBasePaths.add(appCtx.getFilesDir().getAbsolutePath());
            possibleBasePaths.add(Environment.getExternalStorageDirectory().getAbsolutePath());

            StringBuilder logMsg = new StringBuilder("Detecting database files:\n");
            for (String dbName : POSSIBLE_DB_NAMES) {
                logMsg.append("Checking for database: ").append(dbName).append("\n");
                for (String basePath : possibleBasePaths) {
                    File dbFile = new File(basePath, dbName);
                    logMsg.append("  - ").append(dbFile.getAbsolutePath());
                    if (dbFile.exists()) {
                        if (dbFile.canRead() && dbFile.length() > 0) {
                            logMsg.append(" (FOUND - READABLE, size: ").append(dbFile.length()).append(" bytes)\n");
                            Log.d(TAG, logMsg.toString());
                            Log.i(TAG, "Successfully detected database: " + dbName + " at " + dbFile.getAbsolutePath());
                            cachedDbName = dbName;
                            return dbName;
                        } else {
                            logMsg.append(" (FOUND - NOT READABLE or EMPTY)\n");
                        }
                    } else {
                        logMsg.append(" (NOT FOUND)\n");
                    }
                }
                logMsg.append("\n");
            }

            for (String dbName : POSSIBLE_DB_NAMES) {
                File internalDbFile = appCtx.getDatabasePath(dbName);
                if (internalDbFile.exists() && internalDbFile.canRead() && internalDbFile.length() > 0) {
                    Log.i(TAG, "Successfully detected internal database: " + dbName + " at " + internalDbFile.getAbsolutePath());
                    cachedDbName = dbName;
                    return dbName;
                }
            }

            Log.w(TAG, logMsg.toString());
            Log.w(TAG, "No database file found from possible options: " + Arrays.toString(POSSIBLE_DB_NAMES));
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Error detecting available database", e);
            return null;
        }
    }

    /**
     * Resolves the highest-priority readable database file, or the internal fallback path.
     */
    @Nullable
    public static File getDatabaseFile(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        try {
            String detectedDbName = detectAvailableDatabase(appCtx);
            if (detectedDbName == null) {
                Log.w(TAG, "No database detected, using default AeroPara.db");
                detectedDbName = "AeroPara.db";
                cachedDbName = detectedDbName;
            }

            List<File> possibleDbLocations = new ArrayList<>();
            possibleDbLocations.add(new File("/storage/emulated/0/Download/App", detectedDbName));

            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File appDir = new File(downloadsDir, DB_DIR);
            File aeroParaDir = new File(appDir, DB_SUBDIR);
            possibleDbLocations.add(new File(appDir, detectedDbName));
            possibleDbLocations.add(new File(aeroParaDir, detectedDbName));
            possibleDbLocations.add(new File(downloadsDir, detectedDbName));
            possibleDbLocations.add(new File("/storage/emulated/0/Download", detectedDbName));
            possibleDbLocations.add(new File(appCtx.getFilesDir(), detectedDbName));
            possibleDbLocations.add(appCtx.getDatabasePath(detectedDbName));
            possibleDbLocations.add(new File(Environment.getExternalStorageDirectory(), detectedDbName));

            for (File dbFile : possibleDbLocations) {
                if (dbFile.exists() && dbFile.canRead()) {
                    Log.d(TAG, "Using database file: " + dbFile.getAbsolutePath());
                    return dbFile;
                }
            }

            Log.w(TAG, "No readable database file found in any location");
            return appCtx.getDatabasePath(detectedDbName);
        } catch (Exception e) {
            Log.e(TAG, "Error getting database file", e);
            try {
                String fallbackDbName = (cachedDbName != null) ? cachedDbName : "AeroPara.db";
                return appCtx.getDatabasePath(fallbackDbName);
            } catch (Exception ex) {
                Log.e(TAG, "Error getting fallback database path", ex);
                return null;
            }
        }
    }

    /**
     * Copies a database file into internal storage using standard Java file I/O (no root/shell).
     */
    @NonNull
    public static DbImportResult copyDatabaseFromSources(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        StringBuilder debugDetail = new StringBuilder("Starting database copy operation\n");

        try {
            String detectedDbName = detectAvailableDatabase(appCtx);
            if (detectedDbName == null) {
                debugDetail.append("No database detected from possible options, using AeroPara.db as fallback\n");
                detectedDbName = "AeroPara.db";
            } else {
                debugDetail.append("Detected database: ").append(detectedDbName).append("\n");
            }

            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            String[] possibleSourcePaths = {
                    Environment.getExternalStorageDirectory() + "/Download/" + DB_DIR + "/" + detectedDbName,
                    downloadsDir + "/" + DB_DIR + "/" + detectedDbName,
                    downloadsDir + "/" + DB_DIR + "/" + DB_SUBDIR + "/" + detectedDbName,
                    "/storage/emulated/0/Download/" + DB_DIR + "/" + detectedDbName
            };

            File destFile = appCtx.getDatabasePath(detectedDbName);
            File destDir = destFile.getParentFile();
            if (destDir != null && !destDir.exists()) {
                boolean mkdirSuccess = destDir.mkdirs();
                debugDetail.append("Created directory structure: ").append(mkdirSuccess).append("\n");
            }

            for (String sourcePath : possibleSourcePaths) {
                File sourceFile = new File(sourcePath);
                debugDetail.append("Testing path: ").append(sourcePath)
                        .append(" (exists: ").append(sourceFile.exists())
                        .append(", readable: ").append(sourceFile.exists() ? sourceFile.canRead() : "N/A")
                        .append(", size: ").append(sourceFile.exists() ? sourceFile.length() : "N/A")
                        .append(")\n");

                if (sourceFile.exists() && sourceFile.canRead()) {
                    try {
                        long totalCopied = copyFile(sourceFile, destFile);
                        if (destFile.exists() && destFile.length() > 0) {
                            debugDetail.append("SUCCESS: Copied with Java IO (")
                                    .append(totalCopied).append(" bytes) using path: ").append(sourcePath).append("\n");
                            return new DbImportResult(true, totalCopied, "Database imported successfully", debugDetail.toString());
                        }
                        debugDetail.append("FAILED: Copy resulted in empty file for path: ").append(sourcePath).append("\n");
                    } catch (IOException e) {
                        debugDetail.append("ERROR: Java IO exception for path ")
                                .append(sourcePath).append(": ").append(e.getMessage()).append("\n");
                    }
                }
            }

            return new DbImportResult(false, 0L, "Database file not found in expected locations", debugDetail.toString());
        } catch (Exception e) {
            debugDetail.append("CRITICAL ERROR in copy process: ").append(e.getMessage()).append("\n");
            return new DbImportResult(false, 0L, "Import error: " + e.getMessage(), debugDetail.toString());
        }
    }

    /**
     * Copies {@code sourceFile} to {@code destFile} using buffered standard Java file I/O.
     */
    public static long copyFile(@NonNull File sourceFile, @NonNull File destFile) throws IOException {
        File parent = destFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        long totalCopied = 0;
        try (FileInputStream fis = new FileInputStream(sourceFile);
             FileOutputStream fos = new FileOutputStream(destFile)) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = fis.read(buffer)) > 0) {
                fos.write(buffer, 0, length);
                totalCopied += length;
            }
            fos.flush();
        }
        return totalCopied;
    }

    @NonNull
    public static String getFallbackDbDisplayName(@NonNull Context context) {
        String detected = detectAvailableDatabase(context.getApplicationContext());
        return detected != null ? detected : "one of: " + Arrays.toString(POSSIBLE_DB_NAMES);
    }

    @Nullable
    public static File getInternalDbDirectory(@NonNull Context context) {
        File destDir = context.getApplicationContext().getDatabasePath("AeroPara.db").getParentFile();
        if (destDir != null && !destDir.exists()) {
            destDir.mkdirs();
        }
        return destDir;
    }
}
