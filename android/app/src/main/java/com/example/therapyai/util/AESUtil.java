package com.example.therapyai.util;

import android.util.Base64;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Arrays;
import java.io.InputStream;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public class AESUtil {
    private static final String TAG = "EncryptionUtils";
    public static final int GCM_IV_LENGTH = 12; // 96 bits
    private static final int GCM_TAG_LENGTH = 128; // 128 bits
    private static final int SALT_LENGTH = 16;        // 16 bytes
    private static final int IV_LENGTH = 16;          // 16 bytes (AES block size)
    private static final int PBKDF2_ITERATIONS = 65536;
    private static final int KEY_LENGTH_BITS = 256;   // 256-bit AES


    /**
     * Encrypt data with AES/GCM, returning [IV + ciphertext].
     */
    public static byte[] encryptAesGcm(byte[] plainData, SecretKey key) throws Exception {
        // Get Cipher instance
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key); // we let the system generate a random IV using keystore

        // Retrieve the random IV that Android assigned
        byte[] iv = cipher.getIV(); // 12 bytes typically

        // Encrypt your plaintext
        byte[] cipherText = cipher.doFinal(plainData);

        // Combine IV + cipherText
        byte[] combined = new byte[iv.length + cipherText.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(cipherText, 0, combined, iv.length, cipherText.length);

        return combined;
    }


    /**
     * Decrypt data previously encrypted by encryptAesGcm (IV at start).
     */
    public static byte[] decryptAesGcm(byte[] combinedIvCipherText, SecretKey key) throws Exception {
        // Extract the IV from the first 12 bytes (GCM_IV_LENGTH = 12)
        byte[] iv = Arrays.copyOfRange(combinedIvCipherText, 0, GCM_IV_LENGTH);
        // Extract the ciphertext
        byte[] cipherText = Arrays.copyOfRange(combinedIvCipherText, GCM_IV_LENGTH, combinedIvCipherText.length);

        // Initialize the Cipher in DECRYPT_MODE with your key + GCM param using that IV
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        cipher.init(Cipher.DECRYPT_MODE, key, spec);

        // Decrypt
        return cipher.doFinal(cipherText);
    }



    public static void encryptFile(File inputFile, File outputFile, SecretKey secretKey) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");

        cipher.init(Cipher.ENCRYPT_MODE, secretKey);
        byte[] iv = cipher.getIV();

        try (
                FileInputStream fis = new FileInputStream(inputFile);
                FileOutputStream fos = new FileOutputStream(outputFile)
        ) {
            // Write IV to the beginning of the file
            fos.write(iv);

            try (CipherOutputStream cos = new CipherOutputStream(fos, cipher)) {
                byte[] buffer = new byte[4096];
                int read;
                while ((read = fis.read(buffer)) != -1) {
                    cos.write(buffer, 0, read);
                }
                cos.flush();
            }
        }
    }

    public static void decryptFile(File inputFile, File outputFile, SecretKey secretKey) throws Exception {
        try (FileInputStream fis = new FileInputStream(inputFile)) {
            // Read IV from beginning of file
            byte[] iv = new byte[GCM_IV_LENGTH];
            int bytesRead = fis.read(iv);
            if (bytesRead != GCM_IV_LENGTH) {
                throw new IllegalArgumentException("Invalid file format - missing IV");
            }

            // Initialize cipher
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);

            try (
                    CipherInputStream cis = new CipherInputStream(fis, cipher);
                    FileOutputStream fos = new FileOutputStream(outputFile)
            ) {
                byte[] buffer = new byte[4096];
                int read;
                while ((read = cis.read(buffer)) != -1) {
                    fos.write(buffer, 0, read);
                }
                fos.flush();
            }
        }
    }

    /**
     * Securely delete the original file if needed (basic approach).
     * Real solutions might overwrite the file contents before deleting, etc.
     */
    public static void secureDelete(File file) {
        if (file == null || !file.exists()) return;
        try {
            SecureRandom random = new SecureRandom();
            byte[] overwrite = new byte[4096];
            long length = file.length();

            try (FileOutputStream fos = new FileOutputStream(file)) {
                long pos = 0;
                while (pos < length) {
                    random.nextBytes(overwrite);
                    int toWrite = (int) Math.min(overwrite.length, length - pos);
                    fos.write(overwrite, 0, toWrite);
                    pos += toWrite;
                }
                fos.flush();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error overwriting file: ", e);
        }
        // Finally delete
        file.delete();
    }

    public static CipherInputStream createDecryptingInputStream(InputStream encryptedInputStream, SecretKey secretKey) throws Exception {
        byte[] iv = new byte[GCM_IV_LENGTH];
        int bytesRead = encryptedInputStream.read(iv);
        if (bytesRead != GCM_IV_LENGTH) {
            throw new IllegalArgumentException("Invalid encrypted file format: IV is missing or incomplete.");
        }
        Log.d(TAG, "AESUtil: Read Audio IV for decryption: " + Base64.encodeToString(iv, Base64.NO_WRAP)); // Log IV

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);

        return new CipherInputStream(encryptedInputStream, cipher);
    }


    /*
      ************************************************************
      START: FOR QR CODE AND SIMPLE ENCRYPTION!
      ***********************************************************
      */

    /**
     * Encrypts plainText using AES-CBC with a passphrase.
     * Returns Base64(salt + iv + ciphertext).
     * Simple for QR code! not data encryption
     */
    public static String encrypt(String plainText, String passphrase) throws Exception {
        // Generate salt
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);

        // Derive key from passphrase + salt
        SecretKey secretKey = deriveKey(passphrase, salt);

        // Generate IV
        byte[] iv = new byte[IV_LENGTH];
        new SecureRandom().nextBytes(iv);
        IvParameterSpec ivParam = new IvParameterSpec(iv);

        // Encrypt using AES/CBC/PKCS5Padding
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivParam);
        byte[] ciphertext = cipher.doFinal(plainText.getBytes("UTF-8"));

        // Combine salt + iv + ciphertext
        byte[] combined = new byte[salt.length + iv.length + ciphertext.length];
        System.arraycopy(salt, 0, combined, 0, salt.length);
        System.arraycopy(iv, 0, combined, salt.length, iv.length);
        System.arraycopy(ciphertext, 0, combined, salt.length + iv.length, ciphertext.length);

        // Base64-encode
        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    /**
     * Decrypts Base64(salt + iv + ciphertext) using AES-CBC with the passphrase.
     */
    public static String decrypt(String base64Data, String passphrase) throws Exception {
        // Decode Base64
        byte[] combined = Base64.decode(base64Data, Base64.NO_WRAP);

        // Extract salt, iv, and ciphertext
        byte[] salt = new byte[SALT_LENGTH];
        byte[] iv = new byte[IV_LENGTH];
        byte[] ciphertext = new byte[combined.length - SALT_LENGTH - IV_LENGTH];

        System.arraycopy(combined, 0, salt, 0, SALT_LENGTH);
        System.arraycopy(combined, SALT_LENGTH, iv, 0, IV_LENGTH);
        System.arraycopy(combined, SALT_LENGTH + IV_LENGTH, ciphertext, 0, ciphertext.length);

        // Derive key
        SecretKey secretKey = deriveKey(passphrase, salt);

        // Decrypt
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, secretKey, new IvParameterSpec(iv));
        byte[] decrypted = cipher.doFinal(ciphertext);

        // Convert bytes to UTF-8 string
        return new String(decrypted, "UTF-8");
    }

    public static SecretKey generateRandomAesKey() throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256); // AES-256
        return keyGen.generateKey();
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
    /*
      ************************************************************
      END: FOR QR CODE AND SIMPLE ENCRYPTION!
      ***********************************************************
      */

}
