package com.example.brahmastra.utils;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Persistent rolling security audit logger stored in app-private storage.
 * Writes are dispatched to a single background executor so callers on the UI
 * thread never block on file I/O.
 */
public final class SecurityAuditLogger {

    private static final String TAG = "SecurityAuditLogger";
    private static final String LOG_FILE_NAME = "security_audit.log";
    private static final int MAX_LOG_LINES = 500;
    private static final int ROTATE_THRESHOLD = 550;
    private static final Object LOCK = new Object();

    private static final ExecutorService LOG_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "brahmastra-audit-log");
        t.setDaemon(true);
        return t;
    });

    private static final ThreadLocal<SimpleDateFormat> TIMESTAMP_FORMAT =
            ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US));

    private static int approximateLineCount = -1;

    private SecurityAuditLogger() {
    }

    public static void log(Context context, String eventType, String details) {
        if (context == null) {
            return;
        }
        final File filesDir = context.getApplicationContext().getFilesDir();
        SimpleDateFormat fmt = TIMESTAMP_FORMAT.get();
        final String timestamp = fmt != null ? fmt.format(new Date()) : String.valueOf(System.currentTimeMillis());
        final String safeEvent = sanitize(eventType);
        final String safeDetails = sanitize(details);
        final String entry = timestamp + " | " + safeEvent + " | " + safeDetails + "\n";

        LOG_EXECUTOR.execute(() -> writeEntryAsync(filesDir, entry));
    }

    private static void writeEntryAsync(File filesDir, String entry) {
        synchronized (LOCK) {
            try {
                File file = new File(filesDir, LOG_FILE_NAME);
                if (approximateLineCount < 0) {
                    approximateLineCount = file.exists() ? readAllLines(file).size() : 0;
                }
                // Fast append on normal calls
                try (FileOutputStream fos = new FileOutputStream(file, true)) {
                    fos.write(entry.getBytes(StandardCharsets.UTF_8));
                }
                approximateLineCount++;

                // Rotate only when exceeding threshold instead of rewriting on every call
                if (approximateLineCount > ROTATE_THRESHOLD) {
                    List<String> lines = readAllLines(file);
                    if (lines.size() > MAX_LOG_LINES) {
                        lines = lines.subList(lines.size() - MAX_LOG_LINES, lines.size());
                    }
                    try (FileOutputStream fos = new FileOutputStream(file, false)) {
                        for (String line : lines) {
                            fos.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                        }
                    }
                    approximateLineCount = lines.size();
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to write audit log", e);
            }
        }
    }

    public static String readRecentLogs(Context context, int maxLines) {
        if (context == null) {
            return "No logs available.";
        }
        synchronized (LOCK) {
            File file = new File(context.getFilesDir(), LOG_FILE_NAME);
            if (!file.exists()) {
                return "No security events recorded yet.";
            }
            List<String> lines = readAllLines(file);
            if (lines.isEmpty()) {
                return "No security events recorded yet.";
            }
            int start = Math.max(0, lines.size() - maxLines);
            StringBuilder sb = new StringBuilder();
            for (int i = lines.size() - 1; i >= start; i--) {
                sb.append(lines.get(i)).append('\n');
            }
            return sb.toString().trim();
        }
    }

    private static String sanitize(String input) {
        if (input == null) {
            return "";
        }
        return input.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static List<String> readAllLines(File file) {
        List<String> lines = new ArrayList<>();
        if (!file.exists()) {
            return lines;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    lines.add(line);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error reading audit log", e);
        }
        return lines;
    }
}
