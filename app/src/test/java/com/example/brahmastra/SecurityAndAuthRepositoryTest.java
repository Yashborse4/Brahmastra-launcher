package com.example.brahmastra;

import com.example.brahmastra.managers.MdmPolicySyncManager;
import com.example.brahmastra.repositories.AuthRepository;
import com.example.brahmastra.services.LockScreenProtectorService;
import com.example.brahmastra.utils.SecureCredentialManager;
import com.example.brahmastra.utils.HomeCanvasFolderHelper;
import com.example.brahmastra.utils.SecurityAuditLogger;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.ShortcutManagerHelper;
import com.example.brahmastra.widgets.AppWidgetHostManager;
import com.example.brahmastra.widgets.WidgetRegistry;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * JVM unit tests covering AuthRepository, MdmPolicySyncManager,
 * SecurityAuditLogger, and LockScreenProtectorService null/fail-closed behavior.
 */
public class SecurityAndAuthRepositoryTest {

    @Test
    public void authRepository_constantsAreNonEmpty() {
        assertTrue(AuthRepository.POSSIBLE_DB_NAMES.length > 0);
        assertTrue(AuthRepository.POSSIBLE_TABLE_NAMES.length > 0);
        assertNotNull(AuthRepository.DB_DIR);
        assertFalse(AuthRepository.DB_DIR.trim().isEmpty());
        assertNotNull(AuthRepository.DB_SUBDIR);
        assertFalse(AuthRepository.DB_SUBDIR.trim().isEmpty());
    }

    @Test
    public void authRepository_detectAvailableTable_nullOrMissingFileReturnsNull() {
        assertNull(AuthRepository.detectAvailableTable(null));
        assertNull(AuthRepository.detectAvailableTable(new File("nonexistent_brahmastra_test.db")));
    }

    @Test
    public void authRepository_copyFile_copiesBytesAccurately() throws IOException {
        File tempDir = Files.createTempDirectory("brahmastra-auth-test").toFile();
        File src = new File(tempDir, "src.bin");
        File dst = new File(tempDir, "nested/dst.bin");
        try {
            byte[] payload = "BrahmastraAuthRepoTest123".getBytes(StandardCharsets.UTF_8);
            Files.write(src.toPath(), payload);

            long copied = AuthRepository.copyFile(src, dst);
            assertEquals(payload.length, copied);
            assertTrue(dst.exists());
            assertArrayEquals(payload, Files.readAllBytes(dst.toPath()));
        } finally {
            dst.delete();
            if (dst.getParentFile() != null) dst.getParentFile().delete();
            src.delete();
            tempDir.delete();
        }
    }

    @Test
    public void mdmPolicySyncManager_syncFromEndpoint_failsClosedOnInvalidInputs() {
        Set<String> allowed = new HashSet<>(Collections.singletonList("mdm.example.com"));

        // Null context
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, "https://mdm.example.com/policy.json"));
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, "https://mdm.example.com/policy.json", allowed, null, null));

        // Null/empty URL
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, null, allowed, null, null));
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, "   ", allowed, null, null));

        // Non-HTTPS URL
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, "http://mdm.example.com/policy.json", allowed, null, null));

        // Empty or null allowedHosts
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, "https://mdm.example.com/policy.json", null, null, null));
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, "https://mdm.example.com/policy.json", Collections.emptySet(), null, null));

        // Unallowlisted host
        assertFalse(MdmPolicySyncManager.syncFromEndpoint(null, "https://evil.example.org/policy.json", allowed, null, null));
    }

    @Test
    public void mdmPolicySyncManager_applyPolicyJson_nullContextOrEmptyPayloadReturnsFalse() {
        assertFalse(MdmPolicySyncManager.applyPolicyJson(null, "{\"show_all_apps\":false}"));
        assertFalse(MdmPolicySyncManager.applyPolicyJson(null, ""));
        assertFalse(MdmPolicySyncManager.applyPolicyJson(null, null));
    }

    @Test
    public void securityAuditLogger_nullContextHandledSafely() {
        SecurityAuditLogger.log(null, "TEST_EVENT", "line1\nline2\rline3");
        String recent = SecurityAuditLogger.readRecentLogs(null, 10);
        assertNotNull(recent);
        assertEquals("No logs available.", recent);
        assertFalse(recent.contains("\n"));
    }

    @Test
    public void lockScreenProtectorService_isServiceEnabled_nullContextReturnsFalse() {
        assertFalse(LockScreenProtectorService.isServiceEnabled(null));
    }

    @Test
    public void sessionManager_timeoutHelpersAreAccurate() {
        assertEquals(30, SessionManager.getSessionTimeoutMinutes());
        assertEquals(0.5, SessionManager.getSessionTimeoutHours(), 0.0001);
        assertEquals(30L * 60L * 1000L, SessionManager.getSessionTimeoutMs());
    }

    @Test
    public void secureCredentialManager_verifyStoredPassword_handlesFormatsAndGuards() {
        // sha256("secret") = 2bb80d537b1da3e38bd30361aa855686bde0eacd7162fef6a25fe97bf527a25b
        String sha256Upper = "sha256:2BB80D537B1DA3E38BD30361AA855686BDE0EACD7162FEF6A25FE97BF527A25B";
        assertTrue(SecureCredentialManager.verifyStoredPassword(sha256Upper, "secret"));
        assertFalse(SecureCredentialManager.verifyStoredPassword(sha256Upper, "wrong"));

        // Invalid PBKDF2 iteration counts must fail closed
        assertFalse(SecureCredentialManager.verifyStoredPassword("$pbkdf2$0$YWJj$YWJj", "secret"));
        assertFalse(SecureCredentialManager.verifyStoredPassword("$pbkdf2$-5$YWJj$YWJj", "secret"));
        assertFalse(SecureCredentialManager.verifyStoredPassword("$pbkdf2$99999999$YWJj$YWJj", "secret"));

        // Null inputs fail closed
        assertFalse(SecureCredentialManager.verifyStoredPassword(null, "secret"));
        assertFalse(SecureCredentialManager.verifyStoredPassword("secret", null));

        // Legacy plaintext comparison
        assertTrue(SecureCredentialManager.verifyStoredPassword("legacyPwd", "legacyPwd"));
        assertFalse(SecureCredentialManager.verifyStoredPassword("legacyPwd", "other"));
    }

    @Test
    public void shortcutManagerHelper_tokenRoundTripAndUnwrap() {
        String pkg = "com.google.android.apps.nbu.paisa.user";
        String id = "scan_qr";
        String key = ShortcutManagerHelper.makeShortcutKey(pkg, id);

        assertTrue(ShortcutManagerHelper.isShortcutKey(key));
        assertFalse(ShortcutManagerHelper.isShortcutKey(pkg));
        assertFalse(ShortcutManagerHelper.isShortcutKey("shortcut:"));
        assertFalse(ShortcutManagerHelper.isShortcutKey("shortcut:/scan_qr"));
        assertFalse(ShortcutManagerHelper.isShortcutKey(null));

        assertEquals(pkg, ShortcutManagerHelper.parsePackageName(key));
        assertEquals(id, ShortcutManagerHelper.parseShortcutId(key));
        assertEquals(pkg, ShortcutManagerHelper.unwrapPackageName(key));
        assertEquals(pkg, ShortcutManagerHelper.unwrapPackageName(pkg));
        assertNull(ShortcutManagerHelper.unwrapPackageName(null));
    }

    @Test
    public void appWidgetHostManager_externalIdParsingAndRowCost() {
        String widgetId = AppWidgetHostManager.makeExternalWidgetId(42);
        assertTrue(AppWidgetHostManager.isExternalWidgetId(widgetId));
        assertFalse(AppWidgetHostManager.isExternalWidgetId(WidgetRegistry.WIDGET_M3_CLOCK));
        assertFalse(AppWidgetHostManager.isExternalWidgetId(null));

        assertEquals(42, AppWidgetHostManager.parseAppWidgetId(widgetId));
        assertEquals(android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID,
                AppWidgetHostManager.parseAppWidgetId("appwidget:notanumber"));
        assertEquals(2, WidgetRegistry.getWidgetRowCost(widgetId));
    }

    @Test
    public void homeCanvasFolderHelper_createEncodeDecodeRenameAndRemove() {
        java.util.Map<String, HomeCanvasFolderHelper.FolderRecord> map = new java.util.LinkedHashMap<>();
        String id = HomeCanvasFolderHelper.createFolderWithApps(map, "Payments", "com.gpay", "com.phonepe");
        String key = HomeCanvasFolderHelper.makeFolderKey(id);

        assertTrue(HomeCanvasFolderHelper.isFolderKey(key));
        assertFalse(HomeCanvasFolderHelper.isFolderKey("com.gpay"));
        assertEquals(id, HomeCanvasFolderHelper.parseFolderId(key));

        assertTrue(HomeCanvasFolderHelper.addAppToFolder(map, id, "com.paytm"));
        assertFalse(HomeCanvasFolderHelper.addAppToFolder(map, id, "com.paytm"));
        assertTrue(HomeCanvasFolderHelper.renameFolder(map, id, "Finance"));

        String encoded = HomeCanvasFolderHelper.encode(map);
        java.util.Map<String, HomeCanvasFolderHelper.FolderRecord> decoded = HomeCanvasFolderHelper.decode(encoded);
        assertEquals(1, decoded.size());
        assertEquals("Finance", decoded.get(id).name);
        assertEquals(3, decoded.get(id).packages.size());

        HomeCanvasFolderHelper.removeAppFromAllFolders(decoded, "com.gpay");
        HomeCanvasFolderHelper.removeAppFromAllFolders(decoded, "com.phonepe");
        HomeCanvasFolderHelper.removeAppFromAllFolders(decoded, "com.paytm");
        assertTrue(decoded.isEmpty());
    }

    @Test
    public void buildConfig_applicationIdMatchesExpectedBasePrefix() {
        assertNotNull(BuildConfig.APPLICATION_ID);
        assertTrue(BuildConfig.APPLICATION_ID.startsWith("com.example.brahmastra"));
    }
}
