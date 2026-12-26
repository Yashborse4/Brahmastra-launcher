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
        // Retry whenever actual radio state disagrees with policy and attempt >= 0
        assertTrue(SystemControlManager.shouldScheduleRetry(false, true, 0));
        assertTrue(SystemControlManager.shouldScheduleRetry(false, true, 2));
        assertTrue(SystemControlManager.shouldScheduleRetry(true, false, 1));
        assertTrue(SystemControlManager.shouldScheduleRetry(false, true, 3));
        assertFalse(SystemControlManager.shouldScheduleRetry(false, false, 0));
        assertFalse(SystemControlManager.shouldScheduleRetry(true, true, 0));
        assertFalse(SystemControlManager.shouldScheduleRetry(false, true, -1));

        // Capped exponential backoff: 1s, 2s, 4s, 15s, 30s, 30s...
        assertEquals(1000L, SystemControlManager.computeRetryDelayMs(-1));
        assertEquals(1000L, SystemControlManager.computeRetryDelayMs(0));
        assertEquals(2000L, SystemControlManager.computeRetryDelayMs(1));
        assertEquals(4000L, SystemControlManager.computeRetryDelayMs(2));
        assertEquals(15000L, SystemControlManager.computeRetryDelayMs(3));
        assertEquals(30000L, SystemControlManager.computeRetryDelayMs(4));
        assertEquals(30000L, SystemControlManager.computeRetryDelayMs(10));

        // Null-safe defaults follow the active product flavor's RADIO_LOCK_ENABLED contract
        assertEquals(!BuildConfig.RADIO_LOCK_ENABLED, SystemControlManager.isWifiAllowed(null));
        assertEquals(!BuildConfig.RADIO_LOCK_ENABLED, SystemControlManager.isBluetoothAllowed(null));
        assertFalse(SystemControlManager.isWifiEnabled(null));
        assertFalse(SystemControlManager.isBluetoothEnabled(null));
        assertFalse(SystemControlManager.hasBluetoothConnectPermission(null));
        assertEquals(SystemControlManager.RadioApplyResult.UNSUPPORTED,
                SystemControlManager.applyWifiPolicy(null, false));
        assertEquals(SystemControlManager.RadioApplyResult.UNSUPPORTED,
                SystemControlManager.applyBluetoothPolicy(null, true));
        assertEquals(5, SystemControlManager.RadioApplyResult.values().length);
    }

    @Test
    public void appConfig_essentialSystemPackages_exemptsCorePackagesOnly() {
        assertTrue(AppConfig.isEssentialSystemPackageName("android"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.android.systemui"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.android.phone"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.android.server.telecom"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.android.emergency"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.android.permissioncontroller"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.google.android.permissioncontroller"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.android.packageinstaller"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.google.android.packageinstaller"));
        assertTrue(AppConfig.isEssentialSystemPackageName("com.android.gms"));

        assertFalse(AppConfig.isEssentialSystemPackageName("com.example.game"));
        assertFalse(AppConfig.isEssentialSystemPackageName("com.android.settings"));
        assertFalse(AppConfig.isEssentialSystemPackageName(null));
    }

    @Test
    public void kioskAppEnforcer_shouldEnforceNow_enforcesPerPackageCooldown() {
        com.example.brahmastra.managers.KioskAppEnforcer.clearCooldowns();

        assertTrue(com.example.brahmastra.managers.KioskAppEnforcer.shouldEnforceNow("com.example.blocked"));
        assertFalse(com.example.brahmastra.managers.KioskAppEnforcer.shouldEnforceNow("com.example.blocked"));
        assertTrue(com.example.brahmastra.managers.KioskAppEnforcer.shouldEnforceNow("com.example.other"));
        assertFalse(com.example.brahmastra.managers.KioskAppEnforcer.shouldEnforceNow(""));
        assertFalse(com.example.brahmastra.managers.KioskAppEnforcer.shouldEnforceNow(null));

        com.example.brahmastra.managers.KioskAppEnforcer.clearCooldowns();
    }

    @Test
    public void homePagesLayout_pruneEmptyPages_alwaysKeepsAtLeastOnePage() {
        List<List<String>> empty = java.util.Collections.singletonList(new java.util.ArrayList<>());
        List<List<String>> pruned = com.example.brahmastra.utils.HomePagesLayoutHelper
                .pruneEmptyPages(empty, java.util.Collections.emptySet());
        assertEquals(1, pruned.size());
        assertTrue(pruned.get(0).isEmpty());

        List<List<String>> allEmpty = Arrays.asList(
                new java.util.ArrayList<>(),
                new java.util.ArrayList<>(),
                new java.util.ArrayList<>()
        );
        List<List<String>> prunedAll = com.example.brahmastra.utils.HomePagesLayoutHelper
                .pruneEmptyPages(allEmpty, java.util.Collections.emptySet());
        assertEquals(1, prunedAll.size());
    }

    @Test
    public void homePagesLayout_pruneEmptyPages_deletesEmptyAndRespectsWidgetPages() {
        List<List<String>> pages = Arrays.asList(
                new java.util.ArrayList<>(Arrays.asList("com.a")),
                new java.util.ArrayList<>(),
                new java.util.ArrayList<>(Arrays.asList("com.b"))
        );
        java.util.Set<Integer> widgetPages = new java.util.HashSet<>(Arrays.asList(1));
        List<List<String>> keptWidget = com.example.brahmastra.utils.HomePagesLayoutHelper
                .pruneEmptyPages(pages, widgetPages);
        assertEquals(3, keptWidget.size());

        List<List<String>> droppedEmpty = com.example.brahmastra.utils.HomePagesLayoutHelper
                .pruneEmptyPages(pages, java.util.Collections.emptySet());
        assertEquals(2, droppedEmpty.size());
        assertEquals(Arrays.asList("com.a"), droppedEmpty.get(0));
        assertEquals(Arrays.asList("com.b"), droppedEmpty.get(1));
    }

    @Test
    public void homePagesLayout_moveAppToPage_removesDuplicatesAcrossSlides() {
        List<List<String>> pages = Arrays.asList(
                new java.util.ArrayList<>(Arrays.asList("com.a", "com.b")),
                new java.util.ArrayList<>(Arrays.asList("com.a", "com.c"))
        );
        List<List<String>> moved = com.example.brahmastra.utils.HomePagesLayoutHelper
                .moveAppToPage(pages, "com.a", 2, 8, java.util.Collections.emptySet());
        // Original duplicate com.a removed from pages 0 and 1, placed only on page 2
        assertEquals(Arrays.asList("com.b"), moved.get(0));
        assertEquals(Arrays.asList("com.c"), moved.get(1));
        assertEquals(Arrays.asList("com.a"), moved.get(2));
        assertEquals(3, moved.size());
    }

    @Test
    public void homePagesLayout_removeApp_prunesEmptyTrailingSlide() {
        List<List<String>> pages = Arrays.asList(
                new java.util.ArrayList<>(Arrays.asList("com.a")),
                new java.util.ArrayList<>(Arrays.asList("com.solo"))
        );
        List<List<String>> after = com.example.brahmastra.utils.HomePagesLayoutHelper
                .removeApp(pages, "com.solo", java.util.Collections.emptySet());
        assertEquals(1, after.size());
        assertEquals(Arrays.asList("com.a"), after.get(0));
    }

    @Test
    public void homePagesLayout_encodeDecode_roundTripsCleanly() {
        List<List<String>> pages = Arrays.asList(
                Arrays.asList("com.a", "com.b"),
                Arrays.asList("com.c"),
                Arrays.asList("com.d", "com.e")
        );
        String encoded = com.example.brahmastra.utils.HomePagesLayoutHelper.encode(pages);
        List<List<String>> decoded = com.example.brahmastra.utils.HomePagesLayoutHelper.decode(encoded);
        assertEquals(3, decoded.size());
        assertEquals(Arrays.asList("com.a", "com.b"), decoded.get(0));
        assertEquals(Arrays.asList("com.c"), decoded.get(1));
        assertEquals(Arrays.asList("com.d", "com.e"), decoded.get(2));

        List<List<String>> fromEmpty = com.example.brahmastra.utils.HomePagesLayoutHelper.decode("");
        assertEquals(1, fromEmpty.size());
        assertTrue(fromEmpty.get(0).isEmpty());
    }

    @Test
    public void appConfig_isSettingsPackage_recognizesAllSixOemPackages() {
        assertTrue(AppConfig.isSettingsPackage("com.android.settings"));
        assertTrue(AppConfig.isSettingsPackage("com.samsung.android.settings"));
        assertTrue(AppConfig.isSettingsPackage("com.coloros.settings"));
        assertTrue(AppConfig.isSettingsPackage("com.oplus.settings"));
        assertTrue(AppConfig.isSettingsPackage("com.miui.settings"));
        assertTrue(AppConfig.isSettingsPackage("com.vivo.settings"));

        assertFalse(AppConfig.isSettingsPackage("com.example.app"));
        assertFalse(AppConfig.isSettingsPackage("com.android.systemui"));
        assertFalse(AppConfig.isSettingsPackage(null));
    }

    @Test
    public void systemControlManager_evaluateEnforcementState_coversAllStates() {
        assertEquals(SystemControlManager.EnforcementState.UNSUPPORTED,
                SystemControlManager.evaluateEnforcementState(false, false, false, true, false));
        assertEquals(SystemControlManager.EnforcementState.ALLOWED,
                SystemControlManager.evaluateEnforcementState(true, true, false, false, false));
        assertEquals(SystemControlManager.EnforcementState.ALLOWED,
                SystemControlManager.evaluateEnforcementState(true, false, false, false, true));
        assertEquals(SystemControlManager.EnforcementState.PERMISSION_MISSING,
                SystemControlManager.evaluateEnforcementState(false, false, true, false, false));
        assertEquals(SystemControlManager.EnforcementState.VIOLATION_RADIO_ON,
                SystemControlManager.evaluateEnforcementState(false, true, false, false, false));
        assertEquals(SystemControlManager.EnforcementState.LOCKED_OS_ENFORCED,
                SystemControlManager.evaluateEnforcementState(false, false, false, false, true));
        assertEquals(SystemControlManager.EnforcementState.LOCKED_OS_ENFORCED,
                SystemControlManager.evaluateEnforcementState(false, false, false, false, false));
    }

    @Test
    public void widgetRegistry_rowCostAndPageCapacity_strictFiveByFive() {
        assertEquals(0, com.example.brahmastra.widgets.WidgetRegistry
                .getWidgetRowCost(com.example.brahmastra.widgets.WidgetRegistry.WIDGET_AT_A_GLANCE));
        assertEquals(2, com.example.brahmastra.widgets.WidgetRegistry
                .getWidgetRowCost(com.example.brahmastra.widgets.WidgetRegistry.WIDGET_M3_CLOCK));
        assertEquals(1, com.example.brahmastra.widgets.WidgetRegistry
                .getWidgetRowCost(com.example.brahmastra.widgets.WidgetRegistry.WIDGET_DEVICE_HEALTH));
        assertEquals(2, com.example.brahmastra.widgets.WidgetRegistry
                .getWidgetRowCost(com.example.brahmastra.widgets.WidgetRegistry.WIDGET_SESSION_SHIFT));

        assertEquals(25, com.example.brahmastra.widgets.WidgetRegistry.getPageAppCapacity(5, 5, 0));
        assertEquals(15, com.example.brahmastra.widgets.WidgetRegistry.getPageAppCapacity(5, 5, 2));
        assertEquals(20, com.example.brahmastra.widgets.WidgetRegistry.getPageAppCapacity(5, 5, 1));
        assertEquals(5, com.example.brahmastra.widgets.WidgetRegistry.getPageAppCapacity(5, 5, 10));
    }

    @Test
    public void homePagesLayout_insertAndCascadeOverflow_pushesTailToNextSlide() {
        List<List<String>> pages = Arrays.asList(
                new java.util.ArrayList<>(Arrays.asList("com.a", "com.b"))
        );
        com.example.brahmastra.utils.HomePagesLayoutHelper.CascadeResult res =
                com.example.brahmastra.utils.HomePagesLayoutHelper.insertAndCascadeOverflow(
                        pages, "com.c", 0, 8, new int[]{2, 2}, java.util.Collections.emptySet());
        assertTrue(res.overflowedToNextSlide);
        assertFalse(res.overflowDropped);
        assertEquals(1, res.firstOverflowTargetPage);
        assertEquals(2, res.pages.size());
        assertEquals(Arrays.asList("com.a", "com.b"), res.pages.get(0));
        assertEquals(Arrays.asList("com.c"), res.pages.get(1));
    }

    @Test
    public void homePagesLayout_insertAndCascadeOverflow_cascadesAcrossMultipleSlides() {
        List<List<String>> pages = Arrays.asList(
                new java.util.ArrayList<>(Arrays.asList("com.a", "com.b")),
                new java.util.ArrayList<>(Arrays.asList("com.c", "com.d"))
        );
        com.example.brahmastra.utils.HomePagesLayoutHelper.CascadeResult res =
                com.example.brahmastra.utils.HomePagesLayoutHelper.insertAndCascadeOverflow(
                        pages, "com.e", 0, 8, new int[]{2, 2, 2}, java.util.Collections.emptySet());
        assertTrue(res.overflowedToNextSlide);
        assertFalse(res.overflowDropped);
        assertEquals(3, res.pages.size());
        assertEquals(Arrays.asList("com.a", "com.b"), res.pages.get(0));
        assertEquals(Arrays.asList("com.e", "com.c"), res.pages.get(1));
        assertEquals(Arrays.asList("com.d"), res.pages.get(2));
    }

    @Test
    public void homePagesLayout_insertAndCascadeOverflow_rejectsWhenMaxPagesFull() {
        List<List<String>> pages = Arrays.asList(
                new java.util.ArrayList<>(Arrays.asList("com.a", "com.b")),
                new java.util.ArrayList<>(Arrays.asList("com.c", "com.d"))
        );
        com.example.brahmastra.utils.HomePagesLayoutHelper.CascadeResult res =
                com.example.brahmastra.utils.HomePagesLayoutHelper.insertAndCascadeOverflow(
                        pages, "com.e", 0, 2, new int[]{2, 2}, java.util.Collections.emptySet());
        assertTrue(res.overflowDropped);
        assertFalse(res.overflowedToNextSlide);
        assertEquals(2, res.pages.size());
        assertEquals(Arrays.asList("com.a", "com.b"), res.pages.get(0));
        assertEquals(Arrays.asList("com.c", "com.d"), res.pages.get(1));
    }

    @Test
    public void homePagesLayout_rebalancePages_respectsWidgetRowCost() {
        List<List<String>> pages = Arrays.asList(
                new java.util.ArrayList<>(Arrays.asList("com.1", "com.2", "com.3", "com.4", "com.5"))
        );
        // Suppose page 0 now has a 2-row clock leaving capacity=3, page 1 has capacity=5
        com.example.brahmastra.utils.HomePagesLayoutHelper.CascadeResult res =
                com.example.brahmastra.utils.HomePagesLayoutHelper.rebalancePages(
                        pages, 8, new int[]{3, 5}, java.util.Collections.emptySet());
        assertTrue(res.overflowedToNextSlide);
        assertFalse(res.overflowDropped);
        assertEquals(2, res.pages.size());
        assertEquals(Arrays.asList("com.1", "com.2", "com.3"), res.pages.get(0));
        assertEquals(Arrays.asList("com.4", "com.5"), res.pages.get(1));
    }

    @Test
    public void widgetStyleHelper_scalesAndClamps_matchSpec() {
        assertEquals(0.85f, com.example.brahmastra.utils.WidgetStyleHelper.resolveClockSizeScale("compact"), 0.001f);
        assertEquals(1.0f, com.example.brahmastra.utils.WidgetStyleHelper.resolveClockSizeScale("regular"), 0.001f);
        assertEquals(1.18f, com.example.brahmastra.utils.WidgetStyleHelper.resolveClockSizeScale("large"), 0.001f);
        assertEquals(1.0f, com.example.brahmastra.utils.WidgetStyleHelper.resolveClockSizeScale(null), 0.001f);

        assertEquals(0.88f, com.example.brahmastra.utils.WidgetStyleHelper.resolveIconSizeScale("compact"), 0.001f);
        assertEquals(1.0f, com.example.brahmastra.utils.WidgetStyleHelper.resolveIconSizeScale("default"), 0.001f);
        assertEquals(1.12f, com.example.brahmastra.utils.WidgetStyleHelper.resolveIconSizeScale("large"), 0.001f);

        assertEquals(12, com.example.brahmastra.utils.WidgetStyleHelper.clampCornerRadiusDp(0));
        assertEquals(12, com.example.brahmastra.utils.WidgetStyleHelper.clampCornerRadiusDp(12));
        assertEquals(22, com.example.brahmastra.utils.WidgetStyleHelper.clampCornerRadiusDp(22));
        assertEquals(32, com.example.brahmastra.utils.WidgetStyleHelper.clampCornerRadiusDp(32));
        assertEquals(32, com.example.brahmastra.utils.WidgetStyleHelper.clampCornerRadiusDp(64));
    }

    @Test
    public void widgetStyleHelper_dateAndTimePatterns_coverAllOptions() {
        assertEquals("EEEE, MMMM d", com.example.brahmastra.utils.WidgetStyleHelper.resolveDatePattern("full"));
        assertEquals("EEE, MMM d", com.example.brahmastra.utils.WidgetStyleHelper.resolveDatePattern("short"));
        assertEquals("", com.example.brahmastra.utils.WidgetStyleHelper.resolveDatePattern("hidden"));

        assertEquals("HH:mm:ss", com.example.brahmastra.utils.WidgetStyleHelper.resolveTimePattern(true, true));
        assertEquals("HH:mm", com.example.brahmastra.utils.WidgetStyleHelper.resolveTimePattern(true, false));
        assertEquals("h:mm:ss a", com.example.brahmastra.utils.WidgetStyleHelper.resolveTimePattern(false, true));
        assertEquals("h:mm a", com.example.brahmastra.utils.WidgetStyleHelper.resolveTimePattern(false, false));

        assertEquals("HH", com.example.brahmastra.utils.WidgetStyleHelper.resolveStackedHourPattern(true));
        assertEquals("hh", com.example.brahmastra.utils.WidgetStyleHelper.resolveStackedHourPattern(false));
    }

    @Test
    public void widgetStyleHelper_fontFamilyNames_coverAllPresets() {
        assertEquals("sans-serif", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName("sans"));
        assertEquals("sans-serif-light", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName("light"));
        assertEquals("sans-serif-black", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName("bold"));
        assertEquals("sans-serif-condensed", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName("condensed"));
        assertEquals("serif", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName("serif"));
        assertEquals("monospace", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName("mono"));
        assertEquals("sans-serif-medium", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName("medium"));
        assertEquals("sans-serif", com.example.brahmastra.utils.WidgetStyleHelper.resolveFontFamilyName(null));
    }
}
