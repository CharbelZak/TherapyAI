package com.example.therapyai.data.local;

import android.content.Context;
import android.content.SharedPreferences;

public class SessionManager { // in memory session manager
    // TODO: add timeout logic
    private static SessionManager instance;
    public enum UserType { PATIENT, THERAPIST }
    private UserType userType;
    private String userId;
    private String userPassword;
    private String userEmail;
    private long backgroundTime;
    private Context context;
    private static final String PREFS_NAME = "AppPrefs";
    private static final String KEY_USER_TYPE = "key_user_type";
    private SharedPreferences prefs;

    private SessionManager(Context context) {
//        // Use application context to avoid leaks
//        prefs = context.getApplicationContext()
//                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
//
//        // Read from SharedPreferences
//        String storedValue = prefs.getString(KEY_USER_TYPE, null);
//        if (storedValue != null) {
//            userType = UserType.valueOf(storedValue);
//        }
    }

    /**
     * Initialize once in Application or somewhere central.
     */
    public static void init(Context context) {
        if (instance == null) {
            instance = new SessionManager(context);
        }
    }

    /**
     * Get the singleton instance. Make sure you have called init() first!
     */
    public static SessionManager getInstance() {
        if (instance == null) {
            throw new IllegalStateException("SessionManager not initialized. Call init(context) first.");
        }
        return instance;
    }

    /**
     * Get current user type (null if not set).
     */
    public UserType getUserType() {
//        if (userType == null) {
//            String storedValue = prefs.getString(KEY_USER_TYPE, null);
//            userType = UserType.valueOf(storedValue);
//        }
        return userType;
    }

    /**
     * Set user type and persist it.
     */
    public void setUserType(UserType userType) {
        this.userType = userType;
//        prefs.edit().putString(KEY_USER_TYPE, userType.name()).apply();
    }


    public static void setInstance(SessionManager instance) {
        SessionManager.instance = instance;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUserPassword() {
        return userPassword;
    }

    public void setUserPassword(String userPassword) {
        this.userPassword = userPassword;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public void setUserEmail(String userEmail) {
        this.userEmail = userEmail;
    }

    public long getBackgroundTime() {
        return backgroundTime;
    }

    public void setBackgroundTime(long backgroundTime) {
        this.backgroundTime = backgroundTime;
    }

    public void logout() {
        userType = null;
    }

    public boolean isSessionValid() {
        return userType != null;
    }


}
