package com.example.therapyai.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class LocalStorageManager {
    private static final String PREF_NAME = "UserSession";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_USER_ID = "userId"; // email for now
    private static final String KEY_USER_PASSWORD = "userPassword";
//    private static final String KEY_USER_EMAIL = "userEmail";
    private static final String KEY_REMEMBER_ME = "rememberMe";
    private static final String KEY_USER_TYPE = "userType";
    private static final String KEY_THEME_MODE = "themeMode";

    public static final String PATIENT = "Patient";
    public static final String APOTROPOS = "Apotropos";
    public static final String WORKER = "Worker";
    public static final String THERAPIST = "Therapist";
    public static final int PATIENT_INT = 1;
    public static final int APOTROPOS_INT = 1;
    public static final int WORKER_INT = 2;
    public static final int THERAPIST_INT = 3;





    private static final int TIME_OUT = 10; // 10 seconds

    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;
    private Context context;
    private ExecutorService executorService;

    public LocalStorageManager(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = prefs.edit();
        executorService = Executors.newSingleThreadExecutor();
    }

    public void createLoginSession(String userId, String userPassword, boolean rememberMe, String userType) {
        editor.putBoolean(KEY_IS_LOGGED_IN, false);
        editor.putBoolean(KEY_REMEMBER_ME, rememberMe);
        editor.putString(KEY_USER_ID, userId);
        editor.putString(KEY_USER_PASSWORD, userPassword); // TODO: Store hashed password
        editor.putString(KEY_USER_TYPE, userType); // TODO: Implement user type selection
        editor.commit();
    }

    // Check if user is logged in
    public boolean isLoggedIn() {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    // Check if 'Remember Me' is enabled
    public boolean isRememberMeEnabled() {
        return prefs.getBoolean(KEY_REMEMBER_ME, false);
    }

    // Get user ID
    public String getUserId() {
        return prefs.getString(KEY_USER_ID, null);
    }

    // Get user type
    public String getUserType() {
        return prefs.getString(KEY_USER_TYPE, null);
    }



    /**
     * Asynchronously verifies the user's login status.
     *
     * @param callback The callback to handle authentication results.
     */
    public void verifyLoginStatus(final AuthCallback callback) {
        Future<?> future = executorService.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    // TODO: Implement actual verification logic with our cloud database
//                    String userId = getUserId();
//                    String userPassword = prefs.getString(KEY_USER_PASSWORD, null);
//                    // here we would verify it with our cloud database

                    // for now just check if login is true
                    boolean isLoggedIn = isLoggedIn();
                    Thread.sleep(1500); // Simulating network delay
                    if (isLoggedIn) {
                        callback.onAuthSuccess();
                    } else {
                        callback.onAuthFailure();
                    }
                } catch (InterruptedException e) {
                    Log.e("SessionManager", "Authentication interrupted", e);
                    callback.onAuthError(e);
                } catch (Exception e) {
                    Log.e("SessionManager", "Authentication error", e);
                    callback.onAuthError(e);
                }
            }
        });

        executorService.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    future.get(TIME_OUT, TimeUnit.SECONDS);
                } catch (TimeoutException e) {
                    future.cancel(true);
                    callback.onAuthError(new Exception("Authentication timed out."));
                } catch (Exception e) {
                    future.cancel(true);
                    callback.onAuthError(e);
                }
            }
        });
    }


    public void logout() { // TODO: Implement actual logout logic with session clearance ( if needed )
        editor.remove(KEY_IS_LOGGED_IN);
        editor.remove(KEY_REMEMBER_ME);
        editor.remove(KEY_USER_ID);
        editor.remove(KEY_USER_PASSWORD);
        editor.remove(KEY_USER_TYPE);
        editor.commit();
        editor.apply();
    }

    public void destroy() {
        if(isRememberMeEnabled()){
            editor.putBoolean(KEY_IS_LOGGED_IN, false);
            return;
        }
        logout();
    }

    /**
     * Cleans up resources when no longer needed.
     */
    public void shutdown() {
        if (executorService != null && !executorService.isShutdown()) {
            executorService.shutdown();
        }
    }

    /**
     * Save theme mode (true for dark, false for light)
     * */
    public void setApplyTheme(int mode) {
        editor.putInt(KEY_THEME_MODE, mode);
        editor.apply();
        switch (mode) {
            case 2: // Dark Mode
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case 1: // Light Mode
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case -1: // System Default
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    /**
     * Retrieve theme mode
     * */
    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, -1); // -1 is default value, system default
    }

    public void applyThemeFromPreferences() {
        int themeMode = getThemeMode();

        switch (themeMode) {
            case 2: // Dark Mode
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case 1: // Light Mode
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case -1: // System Default
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    public int getUserTypeInt() {
        switch (prefs.getString(KEY_USER_TYPE, "default")) {
            case PATIENT:
                return PATIENT_INT;
            case APOTROPOS:
                return APOTROPOS_INT;
            case WORKER:
                return WORKER_INT;
            case THERAPIST:
                return THERAPIST_INT;
            default:
                return 1;
        }
    }
}
