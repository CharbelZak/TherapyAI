package com.example.therapyai.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;


import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.therapyai.R;

public class LocalStorageManager {
    private static final String PREF_NAME = "LocalStorage";
    private static final String KEY_THEME_MODE = "themeMode";
    private static final int TIME_OUT = 10; // 10 seconds

    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;

    public LocalStorageManager(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = prefs.edit();
    }



    /**
     * Save theme mode (true for dark, false for light)
     * */
    public void setApplyTheme(int mode) {
        editor.putInt(KEY_THEME_MODE, mode).apply();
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
        int mode = prefs.getInt(KEY_THEME_MODE, -400);
        if (mode == -400) {
            // Set default theme mode
            editor.putInt(KEY_THEME_MODE, -1).apply();
            return -1;
        }
        return mode; // -1 is default value, system default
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

    public static void setNavigationBarStyle(Activity activity, boolean isLightTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) { // API 26+
            Window window = activity.getWindow();

            // Set navigation bar color
            if (isLightTheme) {
                window.setNavigationBarColor(activity.getResources().getColor(R.color.background_light));
            } else {
                window.setNavigationBarColor(activity.getResources().getColor(R.color.background_dark));
            }

            // Use WindowInsetsControllerCompat for consistent behavior
            View decorView = window.getDecorView();
            WindowInsetsControllerCompat insetsController = new WindowInsetsControllerCompat(window, decorView);
            if (isLightTheme) {
                insetsController.setAppearanceLightNavigationBars(true); // Dark icons for light theme
            } else {
                insetsController.setAppearanceLightNavigationBars(false); // Light icons for dark theme
            }
        } else {
            // Fallback for older APIs
            Window window = activity.getWindow();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) { // API 21+
                if (isLightTheme) {
                    window.setNavigationBarColor(activity.getResources().getColor(R.color.background_light));
                } else {
                    window.setNavigationBarColor(activity.getResources().getColor(R.color.background_dark));
                }
            }
        }
    }

    public static boolean isSystemInDarkTheme(Context context) {
        int nightModeFlags = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
    }
}
