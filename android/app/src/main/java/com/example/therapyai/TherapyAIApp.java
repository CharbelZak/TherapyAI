package com.example.therapyai;

import android.app.Application;
import android.util.Log;

import androidx.room.Room;

import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.LocalStorageManager;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.local.dao.CategoryDao;
import com.example.therapyai.data.local.db.AppDatabase;
import com.example.therapyai.data.local.models.CategoryItem;
import com.example.therapyai.data.repository.AuthRepository;
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.utils.AESUtil;

import java.util.List;

import javax.crypto.SecretKey;

public class TherapyAIApp extends Application {
    private static final String TAG = "TherapyAIApp";
    private static TherapyAIApp instance;
    private AppDatabase db;


    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        SessionManager.init(this);
        EphemeralPrefs.init(this);
        LocalStorageManager.init(this);

        // Apply theme mode from preferences
        LocalStorageManager.getInstance().applyThemeFromPreferences();

        SearchRepository.init(true); // TODO: change to false when adding api source
        AuthRepository.init(true); // TODO: change to false when adding api source


        db = Room.databaseBuilder(getApplicationContext(),
                AppDatabase.class, "app-database").allowMainThreadQueries().build(); // TODO: change later to background thread

        addDefaultEntries();

    }

    public static TherapyAIApp getInstance() {
        return instance;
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
