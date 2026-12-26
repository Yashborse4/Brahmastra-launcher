package com.example.brahmastra.managers;

import android.content.Context;
import android.content.Intent;
import android.content.RestrictionsManager;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.utils.SecurityAuditLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.HttpsURLConnection;

/**
 * Applies enterprise MDM policies from Android Managed Configurations (RestrictionsManager)
 * or a JSON policy payload synced from an organization endpoint.
 */
public final class MdmPolicySyncManager {

    private static final String TAG = "MdmPolicySync";
    private static final int MAX_POLICY_BYTES = 64 * 1024; // 64 KB cap
    private static final String HEADER_SIGNATURE = "X-Brahmastra-Signature";
    private static final String KEY_ALLOWED_MDM_HOSTS = "mdm_allowed_hosts";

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
            BrahmastraDeviceAdminReceiver.syncLockTaskPackages(context);
            SystemControlManager.enforceCurrentPolicies(context);
            Intent refreshIntent = new Intent(AppConfig.ACTION_REFRESH_APP_LIST);
            refreshIntent.setPackage(context.getPackageName());
            context.sendBroadcast(refreshIntent);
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
            BrahmastraDeviceAdminReceiver.syncLockTaskPackages(context);
            SystemControlManager.enforceCurrentPolicies(context);
            Intent refreshIntent = new Intent(AppConfig.ACTION_REFRESH_APP_LIST);
            refreshIntent.setPackage(context.getPackageName());
            context.sendBroadcast(refreshIntent);
            SecurityAuditLogger.log(context, "MDM_JSON_SYNC", "Applied JSON policy");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to parse MDM policy JSON", e);
            return false;
        }
    }

    /**
     * Fetches JSON policy from an allowlisted HTTPS MDM endpoint using hosts
     * configured under {@code mdm_allowed_hosts} in {@link AppConfig#PREF_NAME}.
     * Fails closed when no allowlisted host is configured.
     */
    public static boolean syncFromEndpoint(Context context, String endpointUrl) {
        if (context == null) {
            return false;
        }
        Set<String> allowedHosts = context.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE)
                .getStringSet(KEY_ALLOWED_MDM_HOSTS, null);
        return syncFromEndpoint(context, endpointUrl, allowedHosts, null, null);
    }

    /**
     * Fetches and verifies a JSON policy from an allowlisted HTTPS MDM endpoint
     * (must be called on a background thread).
     *
     * @param context      Application/Activity context
     * @param endpointUrl  HTTPS URL to fetch policy JSON from
     * @param allowedHosts Non-empty set of permitted hostnames (case-insensitive)
     * @param bearerToken  Optional Bearer token for Authorization header
     * @param hmacSecret   Optional HMAC-SHA256 shared secret to verify {@value #HEADER_SIGNATURE}
     */
    public static boolean syncFromEndpoint(Context context,
                                           String endpointUrl,
                                           Set<String> allowedHosts,
                                           String bearerToken,
                                           String hmacSecret) {
        if (context == null || endpointUrl == null || endpointUrl.trim().isEmpty()) {
            return false;
        }
        if (allowedHosts == null || allowedHosts.isEmpty()) {
            Log.w(TAG, "Refusing remote MDM sync: no allowedHosts configured");
            return false;
        }
        HttpsURLConnection conn = null;
        try {
            URL url = new URL(endpointUrl.trim());
            if (!"https".equalsIgnoreCase(url.getProtocol())) {
                Log.w(TAG, "Refusing remote MDM sync: non-HTTPS scheme");
                return false;
            }
            String host = url.getHost() != null ? url.getHost().toLowerCase(Locale.ROOT) : "";
            boolean hostAllowed = false;
            for (String allowed : allowedHosts) {
                if (allowed != null && host.equals(allowed.trim().toLowerCase(Locale.ROOT))) {
                    hostAllowed = true;
                    break;
                }
            }
            if (!hostAllowed) {
                Log.w(TAG, "Refusing remote MDM sync: host not in allowlist: " + host);
                return false;
            }

            conn = (HttpsURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("GET");
            if (bearerToken != null && !bearerToken.trim().isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + bearerToken.trim());
            }
            if (conn.getResponseCode() != HttpsURLConnection.HTTP_OK) {
                return false;
            }

            int contentLength = conn.getContentLength();
            if (contentLength > MAX_POLICY_BYTES) {
                Log.w(TAG, "Refusing remote MDM policy: contentLength exceeds cap (" + contentLength + ")");
                return false;
            }

            byte[] payloadBytes = readBounded(conn.getInputStream(), MAX_POLICY_BYTES);
            if (payloadBytes == null) {
                Log.w(TAG, "Refusing remote MDM policy: response exceeded " + MAX_POLICY_BYTES + " bytes");
                return false;
            }

            if (hmacSecret != null && !hmacSecret.isEmpty()) {
                String providedSig = conn.getHeaderField(HEADER_SIGNATURE);
                if (!verifyHmacSha256(payloadBytes, hmacSecret, providedSig)) {
                    Log.w(TAG, "Refusing remote MDM policy: HMAC signature mismatch");
                    SecurityAuditLogger.log(context, "MDM_SYNC_REJECTED", "Invalid HMAC signature");
                    return false;
                }
            }

            return applyPolicyJson(context, new String(payloadBytes, StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.w(TAG, "Remote MDM sync failed: " + e.getMessage());
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static byte[] readBounded(InputStream inputStream, int maxBytes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int read;
        try (InputStream in = inputStream) {
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    return null;
                }
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }

    private static boolean verifyHmacSha256(byte[] payload, String secret, String providedHex) {
        if (providedHex == null || providedHex.trim().isEmpty()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(payload);
            StringBuilder sb = new StringBuilder(expected.length * 2);
            for (byte b : expected) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            byte[] expectedBytes = sb.toString().getBytes(StandardCharsets.US_ASCII);
            byte[] providedBytes = providedHex.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(expectedBytes, providedBytes);
        } catch (Exception e) {
            return false;
        }
    }
}
