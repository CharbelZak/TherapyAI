package com.example.therapyai.util;

import android.util.Base64;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public class AESUtil {
    // Adjust constants as needed
    private static final int SALT_LENGTH = 16;        // 16 bytes
    private static final int IV_LENGTH = 16;          // 16 bytes (AES block size)
    private static final int PBKDF2_ITERATIONS = 65536;
    private static final int KEY_LENGTH_BITS = 256;   // 256-bit AES

    /**
     * Encrypts plainText using AES-CBC with a passphrase.
     * Returns Base64(salt + iv + ciphertext).
     */
    public static String encrypt(String plainText, String passphrase) throws Exception {
        // 1. Generate salt
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);

        // 2. Derive key from passphrase + salt
        SecretKey secretKey = deriveKey(passphrase, salt);

        // 3. Generate IV
        byte[] iv = new byte[IV_LENGTH];
        new SecureRandom().nextBytes(iv);
        IvParameterSpec ivParam = new IvParameterSpec(iv);

        // 4. Encrypt using AES/CBC/PKCS5Padding
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivParam);
        byte[] ciphertext = cipher.doFinal(plainText.getBytes("UTF-8"));

        // 5. Combine salt + iv + ciphertext
        byte[] combined = new byte[salt.length + iv.length + ciphertext.length];
        System.arraycopy(salt, 0, combined, 0, salt.length);
        System.arraycopy(iv, 0, combined, salt.length, iv.length);
        System.arraycopy(ciphertext, 0, combined, salt.length + iv.length, ciphertext.length);

        // 6. Base64-encode
        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    /**
     * Decrypts Base64(salt + iv + ciphertext) using AES-CBC with the passphrase.
     */
    public static String decrypt(String base64Data, String passphrase) throws Exception {
        // 1. Decode Base64
        byte[] combined = Base64.decode(base64Data, Base64.NO_WRAP);

        // 2. Extract salt, iv, and ciphertext
        byte[] salt = new byte[SALT_LENGTH];
        byte[] iv = new byte[IV_LENGTH];
        byte[] ciphertext = new byte[combined.length - SALT_LENGTH - IV_LENGTH];

        System.arraycopy(combined, 0, salt, 0, SALT_LENGTH);
        System.arraycopy(combined, SALT_LENGTH, iv, 0, IV_LENGTH);
        System.arraycopy(combined, SALT_LENGTH + IV_LENGTH, ciphertext, 0, ciphertext.length);

        // 3. Derive key
        SecretKey secretKey = deriveKey(passphrase, salt);

        // 4. Decrypt
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, secretKey, new IvParameterSpec(iv));
        byte[] decrypted = cipher.doFinal(ciphertext);

        // 5. Convert bytes to UTF-8 string
        return new String(decrypted, "UTF-8");
    }

    /**
     * Helper to derive an AES key from passphrase + salt using PBKDF2.
     */
    private static SecretKey deriveKey(String passphrase, byte[] salt) throws Exception {
        KeySpec spec = new PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(keyBytes, "AES");
    }
}
