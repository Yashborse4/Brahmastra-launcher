package com.example.brahmastra;

import com.example.brahmastra.adapters.AppInfoDiffCallback;
import com.example.brahmastra.managers.SystemControlManager;
import com.example.brahmastra.models.AppInfo;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for core Brahmastra Launcher models, adapters, and configuration.
 */
public class BrahmastraUnitTest {

    @Test
    public void appInfoDiffCallback_detectsSameItemsAndChangedLabels() {
        List<AppInfo> oldList = Arrays.asList(
                new AppInfo("com.fighterchecks", "FighterChecks", null),
                new AppInfo("com.su30", "SU30", null)
        );
        List<AppInfo> newList = Arrays.asList(
                new AppInfo("com.fighterchecks", "Anudarshan", null),
                new AppInfo("com.su30", "SU30", null)
        );

        AppInfoDiffCallback callback = new AppInfoDiffCallback(oldList, newList);
        assertEquals(2, callback.getOldListSize());
        assertEquals(2, callback.getNewListSize());
        assertTrue(callback.areItemsTheSame(0, 0));
        assertFalse(callback.areContentsTheSame(0, 0));
        assertTrue(callback.areItemsTheSame(1, 1));
        assertTrue(callback.areContentsTheSame(1, 1));
    }

    @Test
    public void appConfig_containsRequiredOrganizationPackagesAndDefaults() {
        List<String> allowed = Arrays.asList(AppConfig.ALLOWED_PACKAGES);
        assertTrue(allowed.contains("com.fighterchecks"));
        assertTrue(allowed.contains("com.su30"));
        assertTrue(AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS.contains("Power off"));
        assertTrue(AppConfig.SESSION_TIMEOUT_MS > 0);
    }

    @Test
    public void appConfig_whitelistAndLabelHelpersWorkConsistently() {
        assertTrue(AppConfig.isPackageAllowed("com.fighterchecks"));
        assertFalse(AppConfig.isPackageAllowed("com.unauthorized.app"));
        assertFalse(AppConfig.isPackageAllowed(null));

        assertTrue(AppConfig.isAppAllowed(null, "com.su30"));
        assertFalse(AppConfig.isAppAllowed(null, "com.unauthorized.app"));
        assertFalse(AppConfig.isAppAllowed(null, "   "));
        assertFalse(AppConfig.isAppAllowed(null, null));

        assertEquals(AppConfig.getAllowedPackageCount(), AppConfig.getEffectiveAllowedPackages(null).size());
        assertEquals("false|default", AppConfig.getAppConfigSignature(null));

        assertEquals("Anudarshan", AppConfig.resolveCustomAppLabel("com.fighterchecks", "Fallback"));
        assertEquals("Anudarshan", AppConfig.resolveCustomAppLabel("com.anudarshan", "Fallback"));
        assertEquals("LoomsWire", AppConfig.resolveCustomAppLabel("com.loomswire", "Fallback"));
        assertEquals("SU30", AppConfig.resolveCustomAppLabel("com.su30", "Fallback"));
        assertEquals("PO Documents", AppConfig.resolveCustomAppLabel("com.podocument", "Fallback"));
        assertEquals("Custom App", AppConfig.resolveCustomAppLabel("com.example.other", "Custom App"));
        assertEquals("com.example.other", AppConfig.resolveCustomAppLabel("com.example.other", null));
    }

    @Test
    public void secureCredentialManager_verifiesHashedAndLegacyPasswords() {
        String sha256Stored;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest("secret123".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) hex.append(String.format("%02x", b));
            sha256Stored = "sha256:" + hex;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        assertTrue(com.example.brahmastra.utils.SecureCredentialManager.verifyStoredPassword(sha256Stored, "secret123"));
        assertFalse(com.example.brahmastra.utils.SecureCredentialManager.verifyStoredPassword(sha256Stored, "wrong"));
        assertTrue(com.example.brahmastra.utils.SecureCredentialManager.verifyStoredPassword("legacyPwd", "legacyPwd"));
        assertFalse(com.example.brahmastra.utils.SecureCredentialManager.verifyStoredPassword("legacyPwd", "other"));
        assertFalse(com.example.brahmastra.utils.SecureCredentialManager.verifyStoredPassword("$pbkdf2$bad", "x"));
        assertFalse(com.example.brahmastra.utils.SecureCredentialManager.verifyStoredPassword(null, "x"));
        assertFalse(com.example.brahmastra.utils.SecureCredentialManager.verifyStoredPassword("x", null));
    }

    @Test
    public void clockFormats_use12HourNotation() {
        java.text.SimpleDateFormat hourFmt = new java.text.SimpleDateFormat("hh", java.util.Locale.US);
        java.text.SimpleDateFormat minFmt = new java.text.SimpleDateFormat("mm", java.util.Locale.US);
        java.text.SimpleDateFormat compactFmt = new java.text.SimpleDateFormat("h:mm a", java.util.Locale.US);

        java.util.Calendar cal = java.util.Calendar.getInstance(java.util.Locale.US);
        cal.set(2026, java.util.Calendar.DECEMBER, 19, 0, 11, 0);
        assertEquals("12", hourFmt.format(cal.getTime()));
        assertEquals("11", minFmt.format(cal.getTime()));
        assertEquals("12:11 AM", compactFmt.format(cal.getTime()));

        cal.set(2026, java.util.Calendar.DECEMBER, 19, 12, 11, 0);
        assertEquals("12", hourFmt.format(cal.getTime()));
        assertEquals("12:11 PM", compactFmt.format(cal.getTime()));

        cal.set(2026, java.util.Calendar.DECEMBER, 19, 13, 5, 0);
        assertEquals("01", hourFmt.format(cal.getTime()));
        assertEquals("05", minFmt.format(cal.getTime()));
        assertEquals("1:05 PM", compactFmt.format(cal.getTime()));
    }

    @Test
    public void systemControlManager_retryBackoffAndNullSafeDefaults() {
        // Retry only when actual radio state disagrees with policy and attempt is in [0, 3)
        assertTrue(SystemControlManager.shouldScheduleRetry(false, true, 0));
        assertTrue(SystemControlManager.shouldScheduleRetry(false, true, 2));
        assertTrue(SystemControlManager.shouldScheduleRetry(true, false, 1));
        assertFalse(SystemControlManager.shouldScheduleRetry(false, false, 0));
        assertFalse(SystemControlManager.shouldScheduleRetry(true, true, 0));
        assertFalse(SystemControlManager.shouldScheduleRetry(false, true, 3));
        assertFalse(SystemControlManager.shouldScheduleRetry(false, true, -1));

        // Exponential backoff: 1s, 2s, 4s (clamped)
        assertEquals(1000L, SystemControlManager.computeRetryDelayMs(-1));
        assertEquals(1000L, SystemControlManager.computeRetryDelayMs(0));
        assertEquals(2000L, SystemControlManager.computeRetryDelayMs(1));
        assertEquals(4000L, SystemControlManager.computeRetryDelayMs(2));
        assertEquals(4000L, SystemControlManager.computeRetryDelayMs(5));

        // Null-safe defaults & RadioApplyResult enum
        assertFalse(SystemControlManager.isWifiAllowed(null));
        assertFalse(SystemControlManager.isBluetoothAllowed(null));
        assertFalse(SystemControlManager.isWifiEnabled(null));
        assertFalse(SystemControlManager.isBluetoothEnabled(null));
        assertFalse(SystemControlManager.hasBluetoothConnectPermission(null));
        assertEquals(SystemControlManager.RadioApplyResult.UNSUPPORTED,
                SystemControlManager.applyWifiPolicy(null, false));
        assertEquals(SystemControlManager.RadioApplyResult.UNSUPPORTED,
                SystemControlManager.applyBluetoothPolicy(null, true));
        assertEquals(5, SystemControlManager.RadioApplyResult.values().length);
    }
}
