package com.example.therapyai;

import android.app.Application;

import androidx.room.Room;

import com.example.therapyai.data.local.LocalStorageManager;
import com.example.therapyai.data.local.dao.CategoryDao;
import com.example.therapyai.data.local.db.AppDatabase;
import com.example.therapyai.data.local.models.CategoryItem;

import java.util.List;

public class TherapyAIApp extends Application {
    private static TherapyAIApp instance;
    private LocalStorageManager localStorageManager;
    private AppDatabase db;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        // Initialize the SessionManager or other app-wide components
        localStorageManager = new LocalStorageManager(this);
        // Apply theme mode from preferences
        localStorageManager.applyThemeFromPreferences();

        db = Room.databaseBuilder(getApplicationContext(),
                AppDatabase.class, "app-database").allowMainThreadQueries().build(); // TODO: change later to background

        addDefaultEntries();
    }

    public static TherapyAIApp getInstance() {
        return instance;
    }

    public LocalStorageManager getUserManager() {
        return localStorageManager;
    }
    public AppDatabase getDb() {
        return db;
    }

    private void addDefaultEntries() {
        CategoryDao categoryDao = db.categoryDao();
        List<CategoryItem> existingCategories = categoryDao.getAllCategories();

        if (existingCategories == null || existingCategories.isEmpty()) {
            categoryDao.insertAll(
                    new CategoryItem("All"),
                    new CategoryItem("Dialog"),
                    new CategoryItem("VR"),
                    new CategoryItem("Special"),
                    new CategoryItem("+")
            );
        }

    }


}
