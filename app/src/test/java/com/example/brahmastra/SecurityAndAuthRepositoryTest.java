package com.example.brahmastra;

import com.example.brahmastra.managers.MdmPolicySyncManager;
import com.example.brahmastra.repositories.AuthRepository;
import com.example.brahmastra.services.LockScreenProtectorService;
import com.example.brahmastra.utils.SecurityAuditLogger;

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
    public void buildConfig_applicationIdMatchesExpectedBasePrefix() {
        assertNotNull(BuildConfig.APPLICATION_ID);
        assertTrue(BuildConfig.APPLICATION_ID.startsWith("com.example.brahmastra"));
    }
}
