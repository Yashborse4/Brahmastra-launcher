package com.example.brahmastra.managers;

import android.content.Context;
import android.content.RestrictionsManager;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.utils.SecurityAuditLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Applies enterprise MDM policies from Android Managed Configurations (RestrictionsManager)
 * or a JSON policy payload synced from an organization endpoint.
 */
public final class MdmPolicySyncManager {

    private static final String TAG = "MdmPolicySync";

    private MdmPolicySyncManager() {
    }

    /**
     * Reads Android Managed Configurations pushed by an EMM/MDM provider
     * and applies them to BrahmastraPrefs if present.
     */
    public static void applyManagedRestrictions(Context context) {
        if (context == null) {
            return;
        }
        try {
            RestrictionsManager rm = (RestrictionsManager) context.getSystemService(Context.RESTRICTIONS_SERVICE);
            if (rm == null) {
                return;
            }
            Bundle restrictions = rm.getApplicationRestrictions();
            if (restrictions == null || restrictions.isEmpty()) {
                return;
            }
            SharedPreferences.Editor editor = context.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE).edit();
            if (restrictions.containsKey(AppConfig.KEY_SHOW_ALL_APPS)) {
                editor.putBoolean(AppConfig.KEY_SHOW_ALL_APPS, restrictions.getBoolean(AppConfig.KEY_SHOW_ALL_APPS));
            }
            if (restrictions.containsKey(AppConfig.KEY_ALLOW_USER_WIFI)) {
                editor.putBoolean(AppConfig.KEY_ALLOW_USER_WIFI, restrictions.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI));
            }
            if (restrictions.containsKey(AppConfig.KEY_ALLOW_USER_BLUETOOTH)) {
                editor.putBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, restrictions.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH));
            }
            if (restrictions.containsKey(AppConfig.KEY_ALLOW_USER_SETTINGS)) {
                editor.putBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, restrictions.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS));
            }
            if (restrictions.containsKey(AppConfig.KEY_LOCK_PROTECTOR_ENABLED)) {
                editor.putBoolean(AppConfig.KEY_LOCK_PROTECTOR_ENABLED, restrictions.getBoolean(AppConfig.KEY_LOCK_PROTECTOR_ENABLED));
            }
            if (restrictions.containsKey(AppConfig.KEY_POWER_OFF_MENU_TEXTS)) {
                String texts = restrictions.getString(AppConfig.KEY_POWER_OFF_MENU_TEXTS);
                if (texts != null && !texts.trim().isEmpty()) {
                    editor.putString(AppConfig.KEY_POWER_OFF_MENU_TEXTS, texts.trim());
                }
            }
            if (restrictions.containsKey(AppConfig.KEY_WHITELISTED_APPS)) {
                String[] pkgs = restrictions.getStringArray(AppConfig.KEY_WHITELISTED_APPS);
                if (pkgs != null) {
                    Set<String> set = new HashSet<>();
                    for (String p : pkgs) {
                        if (p != null && !p.trim().isEmpty()) set.add(p.trim());
                    }
                    editor.putStringSet(AppConfig.KEY_WHITELISTED_APPS, set);
                }
            }
            editor.apply();
            SecurityAuditLogger.log(context, "MDM_SYNC", "Applied Managed Configurations");
        } catch (Exception e) {
            Log.w(TAG, "Error applying managed restrictions", e);
        }
    }

    /**
     * Parses a JSON policy payload and applies it to BrahmastraPrefs.
     */
    public static boolean applyPolicyJson(Context context, String jsonPayload) {
        if (context == null || jsonPayload == null || jsonPayload.trim().isEmpty()) {
            return false;
        }
        try {
            JSONObject obj = new JSONObject(jsonPayload);
            SharedPreferences.Editor editor = context.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE).edit();
            if (obj.has(AppConfig.KEY_SHOW_ALL_APPS)) {
                editor.putBoolean(AppConfig.KEY_SHOW_ALL_APPS, obj.getBoolean(AppConfig.KEY_SHOW_ALL_APPS));
            }
            if (obj.has(AppConfig.KEY_ALLOW_USER_WIFI)) {
                editor.putBoolean(AppConfig.KEY_ALLOW_USER_WIFI, obj.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI));
            }
            if (obj.has(AppConfig.KEY_ALLOW_USER_BLUETOOTH)) {
                editor.putBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, obj.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH));
            }
            if (obj.has(AppConfig.KEY_ALLOW_USER_SETTINGS)) {
                editor.putBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, obj.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS));
            }
            if (obj.has(AppConfig.KEY_POWER_OFF_MENU_TEXTS)) {
                editor.putString(AppConfig.KEY_POWER_OFF_MENU_TEXTS, obj.getString(AppConfig.KEY_POWER_OFF_MENU_TEXTS));
            }
            if (obj.has(AppConfig.KEY_WHITELISTED_APPS)) {
                JSONArray arr = obj.getJSONArray(AppConfig.KEY_WHITELISTED_APPS);
                Set<String> set = new HashSet<>();
                for (int i = 0; i < arr.length(); i++) {
                    String pkg = arr.optString(i, "").trim();
                    if (!pkg.isEmpty()) set.add(pkg);
                }
                editor.putStringSet(AppConfig.KEY_WHITELISTED_APPS, set);
            }
            editor.apply();
            SecurityAuditLogger.log(context, "MDM_JSON_SYNC", "Applied JSON policy");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to parse MDM policy JSON", e);
            return false;
        }
    }

    /**
     * Fetches JSON policy from an HTTPS MDM endpoint (must be called on background thread).
     */
    public static boolean syncFromEndpoint(Context context, String endpointUrl) {
        if (context == null || endpointUrl == null || !endpointUrl.startsWith("https://")) {
            return false;
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(endpointUrl).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestMethod("GET");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return false;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
            }
            return applyPolicyJson(context, sb.toString());
        } catch (Exception e) {
            Log.w(TAG, "Remote MDM sync failed: " + e.getMessage());
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
