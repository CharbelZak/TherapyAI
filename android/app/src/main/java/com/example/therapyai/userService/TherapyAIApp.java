package com.example.therapyai.userService;

import android.app.Application;

public class TherapyAIApp extends Application {
    private static TherapyAIApp instance;
    private UserManager userManager;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        // Initialize the SessionManager or other app-wide components
        userManager = new UserManager(this);
        // Apply theme mode from preferences
        userManager.applyThemeFromPreferences();
    }

    public static TherapyAIApp getInstance() {
        return instance;
    }

    public UserManager getUserManager() {
        return userManager;
    }
}
