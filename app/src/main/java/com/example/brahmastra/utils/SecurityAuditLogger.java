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

/**
 * Persistent rolling security audit logger stored in app-private storage.
 * Records authentication attempts, lock screen protector triggers, and tamper events.
 */
public final class SecurityAuditLogger {

    private static final String TAG = "SecurityAuditLogger";
    private static final String LOG_FILE_NAME = "security_audit.log";
    private static final int MAX_LOG_LINES = 500;
    private static final Object LOCK = new Object();

    private SecurityAuditLogger() {
    }

    public static void log(Context context, String eventType, String details) {
        if (context == null) {
            return;
        }
        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        String entry = timestamp + " | " + eventType + " | " + (details != null ? details : "");
        synchronized (LOCK) {
            try {
                File file = new File(context.getFilesDir(), LOG_FILE_NAME);
                List<String> lines = readAllLines(file);
                lines.add(entry);
                if (lines.size() > MAX_LOG_LINES) {
                    lines = lines.subList(lines.size() - MAX_LOG_LINES, lines.size());
                }
                try (FileOutputStream fos = new FileOutputStream(file, false)) {
                    for (String line : lines) {
                        fos.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                    }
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
