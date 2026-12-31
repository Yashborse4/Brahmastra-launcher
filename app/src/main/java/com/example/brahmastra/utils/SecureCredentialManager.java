package com.example.brahmastra.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;

/**
 * Stores and verifies Admin credentials using salted PBKDF2-HMAC-SHA256 hashing
 * sealed with an AndroidKeyStore AES-GCM key so plaintext passwords are not
 * relied on at runtime or stored unencrypted on disk.
 */
public final class SecureCredentialManager {

    private static final String TAG = "SecureCredentialMgr";
    private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
    private static final String KEY_ALIAS = "BrahmastraAdminKey";
    private static final String PREF_SECURE = "BrahmastraSecurePrefs";
    private static final String KEY_ADMIN_HASH_ENC = "admin_hash_enc";
    private static final String KEY_ADMIN_SALT = "admin_salt";
    private static final String KEY_ADMIN_ITERATIONS = "admin_iterations";
    private static final int LEGACY_PBKDF2_ITERATIONS = 12000;
    private static final int PBKDF2_ITERATIONS = 100000;
    private static final int MAX_PBKDF2_ITERATIONS = 1_000_000;
    private static final int HASH_KEY_LENGTH = 256;

    private SecureCredentialManager() {
    }

    public static boolean hasAdminPasswordConfigured(Context context) {
        if (context == null) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_SECURE, Context.MODE_PRIVATE);
        return prefs.contains(KEY_ADMIN_HASH_ENC) && prefs.contains(KEY_ADMIN_SALT);
    }

    public static void ensureInitialized(Context context) {
        // No hardcoded default password is seeded in code.
        // First-time Admin login prompts the operator to set a strong password.
        if (!hasAdminPasswordConfigured(context)) {
            Log.i(TAG, "Admin password not yet configured; awaiting first-time setup.");
        }
    }

    /**
     * Verifies a candidate password against a stored value from the employee database.
     * Supports:
     * - "$pbkdf2$<iterations>$<saltBase64>$<hashBase64>"
     * - "sha256:<hex>"
     * - Legacy plaintext rows (compared in constant time via MessageDigest.isEqual)
     */
    public static boolean verifyStoredPassword(String storedValue, String candidate) {
        if (storedValue == null || candidate == null) {
            return false;
        }
        try {
            if (storedValue.startsWith("$pbkdf2$")) {
                String[] parts = storedValue.split("\\$");
                if (parts.length == 5) {
                    int iterations = Integer.parseInt(parts[2]);
                    if (iterations <= 0 || iterations > MAX_PBKDF2_ITERATIONS) {
                        return false;
                    }
                    byte[] salt = Base64.decode(parts[3], Base64.NO_WRAP);
                    byte[] expected = Base64.decode(parts[4], Base64.NO_WRAP);
                    if (salt.length == 0 || expected.length == 0) {
                        return false;
                    }
                    char[] candidateChars = candidate.toCharArray();
                    try {
                        byte[] actual = pbkdf2(candidateChars, salt, iterations, expected.length * 8);
                        return MessageDigest.isEqual(expected, actual);
                    } finally {
                        Arrays.fill(candidateChars, '\0');
                    }
                }
                return false;
            }
            if (storedValue.startsWith("sha256:")) {
                String expectedHex = storedValue.substring("sha256:".length()).trim().toLowerCase(Locale.ROOT);
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] digest = md.digest(candidate.getBytes(StandardCharsets.UTF_8));
                StringBuilder hex = new StringBuilder(digest.length * 2);
                for (byte b : digest) {
                    hex.append(String.format(Locale.ROOT, "%02x", b));
                }
                return MessageDigest.isEqual(
                        expectedHex.getBytes(StandardCharsets.UTF_8),
                        hex.toString().getBytes(StandardCharsets.UTF_8)
                );
            }
            return MessageDigest.isEqual(
                    storedValue.getBytes(StandardCharsets.UTF_8),
                    candidate.getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception e) {
            Log.e(TAG, "Error verifying stored credential", e);
            return false;
        }
    }

    public static void setAdminPassword(Context context, String rawPassword) {
        if (context == null || rawPassword == null || rawPassword.isEmpty()) {
            return;
        }
        char[] passwordChars = rawPassword.toCharArray();
        try {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] hash = pbkdf2(passwordChars, salt, PBKDF2_ITERATIONS, HASH_KEY_LENGTH);
            String sealedHash = encryptWithKeystore(hash);

            context.getSharedPreferences(PREF_SECURE, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_ADMIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(KEY_ADMIN_HASH_ENC, sealedHash)
                    .putInt(KEY_ADMIN_ITERATIONS, PBKDF2_ITERATIONS)
                    .apply();
        } catch (Exception e) {
            Log.e(TAG, "Failed to store admin credential securely", e);
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }

    public static boolean verifyAdminPassword(Context context, String candidate) {
        if (context == null || candidate == null || !hasAdminPasswordConfigured(context)) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_SECURE, Context.MODE_PRIVATE);
        String saltB64 = prefs.getString(KEY_ADMIN_SALT, null);
        String sealedHash = prefs.getString(KEY_ADMIN_HASH_ENC, null);
        if (saltB64 == null || sealedHash == null) {
            return false;
        }
        int iterations = prefs.getInt(KEY_ADMIN_ITERATIONS, LEGACY_PBKDF2_ITERATIONS);
        if (iterations <= 0 || iterations > MAX_PBKDF2_ITERATIONS) {
            iterations = LEGACY_PBKDF2_ITERATIONS;
        }
        char[] candidateChars = candidate.toCharArray();
        try {
            byte[] salt = Base64.decode(saltB64, Base64.NO_WRAP);
            byte[] expectedHash = decryptWithKeystore(sealedHash);
            byte[] candidateHash = pbkdf2(candidateChars, salt, iterations, HASH_KEY_LENGTH);
            boolean match = MessageDigest.isEqual(expectedHash, candidateHash);
            if (match && iterations < PBKDF2_ITERATIONS) {
                // Transparently upgrade legacy lower-iteration hash
                setAdminPassword(context, candidate);
            }
            return match;
        } catch (Exception e) {
            Log.e(TAG, "Error verifying admin credential", e);
            return false;
        } finally {
            Arrays.fill(candidateChars, '\0');
        }
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyLengthBits) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return factory.generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private static SecretKey getOrCreateAesKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return ((KeyStore.SecretKeyEntry) keyStore.getEntry(KEY_ALIAS, null)).getSecretKey();
        }
        KeyGenerator keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER);
        keyGenerator.init(new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return keyGenerator.generateKey();
    }

    private static String encryptWithKeystore(byte[] plainBytes) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey());
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(plainBytes);
        byte[] combined = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private static byte[] decryptWithKeystore(String encoded) throws Exception {
        byte[] combined = Base64.decode(encoded, Base64.NO_WRAP);
        byte[] iv = new byte[12];
        byte[] ciphertext = new byte[combined.length - 12];
        System.arraycopy(combined, 0, iv, 0, 12);
        System.arraycopy(combined, 12, ciphertext, 0, ciphertext.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), new GCMParameterSpec(128, iv));
        return cipher.doFinal(ciphertext);
    }
}
