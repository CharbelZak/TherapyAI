package com.example.therapyai.userService;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class UserManager {
    private static final String PREF_NAME = "UserSession";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_USER_ID = "userId"; // email for now
    private static final String KEY_USER_PASSWORD = "userPassword";
//    private static final String KEY_USER_EMAIL = "userEmail";
    private static final String KEY_REMEMBER_ME = "rememberMe";
    private static final String KEY_USER_TYPE = "userType";


    private static final int TIME_OUT = 10; // 10 seconds

    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;
    private Context context;
    private ExecutorService executorService;

    public UserManager(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = prefs.edit();
        executorService = Executors.newSingleThreadExecutor();
    }

    public void createLoginSession(String userId, String userPassword, boolean rememberMe, String userType) {
        editor.putBoolean(KEY_IS_LOGGED_IN, true);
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
                    boolean isLoggedIn = isLoggedIn();
                    // TODO: Implement actual verification logic with our cloud database
//                    String userId = getUserId();
//                    String userPassword = prefs.getString(KEY_USER_PASSWORD, null);
//                    // here we would verify it with our cloud database

                    // for now just check if login is true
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

    public void logout() { // TODO: Implement actual logout logic with session clearance
        editor.clear();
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
}
