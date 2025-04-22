package com.example.therapyai.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.UserNotAuthenticatedException;
import android.util.Base64;
import android.util.Log;

import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.HIPAAKeyManager;

import javax.crypto.SecretKey;

public class EphemeralPrefs {
    private static final String TAG = "EphemeralPrefs";
    private static final String PREF_NAME = "ephemeral_prefs";

    // Keys for tokens
    private static final String KEY_SESSION_TOKEN = "encrypted_session_token";
    private static final String KEY_REFRESH_TOKEN = "encrypted_refresh_token";

    // Keys for user data
    private static final String KEY_USER_TYPE = "encrypted_user_type";
    private static final String KEY_USER_ID   = "encrypted_user_id";
    private static final String KEY_USER_NAME = "encrypted_user_name";
    private static final String KEY_USER_LAST_NAME = "encrypted_user_last_name";
//    private static final String KEY_DEVICE_ID   = "encrypted_device_id";
    private static final String KEY_USER_EMAIL = "encrypted_user_email";
    private static final String KEY_USER_DATE_BIRTH = "encrypted_user_date_birth";
    private static final String KEY_USER_PASSWORD = "encrypted_user_password";

    private static EphemeralPrefs instance;
    private final SharedPreferences sharedPreferences;

    private EphemeralPrefs(Context context) {
        sharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized void init(Context context) {
        if (instance == null) {
            instance = new EphemeralPrefs(context);
        }
    }

    public static synchronized EphemeralPrefs getInstance() {
        if (instance == null) {
            throw new IllegalStateException("EphemeralPrefs not initialized!");
        }
        return instance;
    }


    public void putEncrypted(String key, String plainValue) {
        if (plainValue == null) {
            // remove key if plainValue is null
            sharedPreferences.edit().remove(key).apply();
            return;
        }

        try {
            SecretKey ephemeralKey = getMasterKey();
            if (ephemeralKey == null) {
                Log.e(TAG, "No ephemeral key available. Cannot encrypt.\nLogging out.");
                SessionManager.getInstance().forceLogout();
                return;
            }
            byte[] encrypted = AESUtil.encryptAesGcm(plainValue.getBytes("UTF-8"), ephemeralKey);
            String base64 = Base64.encodeToString(encrypted, Base64.NO_WRAP);
            sharedPreferences.edit().putString(key, base64).apply();
        } catch (UserNotAuthenticatedException unae) {
            Log.e(TAG, "User not authenticated. Requesting re-auth instead of logout.", unae);
            SessionManager.getInstance().requestReAuthentication();
        } catch (Exception e) {
            Log.e(TAG, "Encryption failed: " + e.getMessage(), e);
            SessionManager.getInstance().forceLogout();
        }
    }

    public String getDecrypted(String key) {
        String base64 = sharedPreferences.getString(key, null);
        if (base64 == null) return null;

        try {
            SecretKey ephemeralKey = getMasterKey();
            if (ephemeralKey == null) {
                // Process was killed. The ephemeral key is lost => can't decrypt.
                Log.e(TAG, "No ephemeral key found. Decryption not possible.\nLogging out.");
                SessionManager.getInstance().forceLogout();
                return null;
            }
            byte[] cipherData = Base64.decode(base64, Base64.NO_WRAP);
            byte[] decrypted = AESUtil.decryptAesGcm(cipherData, ephemeralKey);
            return new String(decrypted, "UTF-8");
        } catch (UserNotAuthenticatedException unae) {
            Log.e(TAG, "User not authenticated. Requesting re-auth instead of logout.", unae);
            SessionManager.getInstance().requestReAuthentication();
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Encryption failed: " + e.getMessage(), e);
            SessionManager.getInstance().forceLogout();
            return null;
        }
    }
    /**
     * Master Key from Keystore
     */
    private static SecretKey getMasterKey() throws Exception {
        return HIPAAKeyManager.getOrCreateKey();
    }

    public String[] getUserFromMemory() {
        String password = getDecrypted(KEY_USER_PASSWORD);
        String email = getDecrypted(KEY_USER_EMAIL);
        if (password == null || email == null) {
            return null;
        }
        return new String[]{email, password};
    }

    // Token helpers
    public void storeSessionToken(String token) {
        putEncrypted(KEY_SESSION_TOKEN, token);
    }

    public String getSessionToken() {
        return getDecrypted(KEY_SESSION_TOKEN);
    }

    public void storeRefreshToken(String token) {
        putEncrypted(KEY_REFRESH_TOKEN, token);
    }

    public String getRefreshToken() {
        return getDecrypted(KEY_REFRESH_TOKEN);
    }

    // User data helpers
    public void storeUserType(String userType) {
        putEncrypted(KEY_USER_TYPE, userType);
    }

    public String getUserType() {
        return getDecrypted(KEY_USER_TYPE);
    }

    public void storeUserId(String userId) {
        putEncrypted(KEY_USER_ID, userId);
    }

    public String getUserId() {
        return getDecrypted(KEY_USER_ID);
    }
    public void storeUserName(String userName) {
        putEncrypted(KEY_USER_NAME, userName);
    }
    public String getUserName() {
        return getDecrypted(KEY_USER_NAME);
    }
    public void storeUserLastName(String userLastName) {
        putEncrypted(KEY_USER_LAST_NAME, userLastName);
    }
    public String getUserLastName() {
        return getDecrypted(KEY_USER_LAST_NAME);
    }

    public void storeUserEmail(String email) {
        putEncrypted(KEY_USER_EMAIL, email);
    }

    public String getUserEmail() {
        return getDecrypted(KEY_USER_EMAIL);
    }

    public void storeUserPassword(String password) {
        putEncrypted(KEY_USER_PASSWORD, password);
    }

    public String getUserPassword() {
        return getDecrypted(KEY_USER_PASSWORD);
    }

    public void storeUserDateOfBirth(String dateOfBirth) {
        putEncrypted(KEY_USER_DATE_BIRTH, dateOfBirth);
    }

    public String getUserDateOfBirth() {
        return getDecrypted(KEY_USER_DATE_BIRTH);
    }



    /**
     * Clear everything stored
     */
    public void clearAll() {
        sharedPreferences.edit().clear().apply();
    }
}
