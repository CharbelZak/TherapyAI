package com.example.therapyai;

import android.app.Application;

import com.example.therapyai.data.local.LocalStorageManager;

public class TherapyAIApp extends Application {
    private static TherapyAIApp instance;
    private LocalStorageManager localStorageManager;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        // Initialize the SessionManager or other app-wide components
        localStorageManager = new LocalStorageManager(this);
        // Apply theme mode from preferences
        localStorageManager.applyThemeFromPreferences();
    }

    public static TherapyAIApp getInstance() {
        return instance;
    }

    public LocalStorageManager getUserManager() {
        return localStorageManager;
    }
}
