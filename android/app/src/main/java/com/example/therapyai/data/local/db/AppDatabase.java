package com.example.therapyai.data.local.db;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import com.example.therapyai.data.local.dao.CardDao;
import com.example.therapyai.data.local.dao.CategoryDao;
import com.example.therapyai.data.local.models.CardItem;
import com.example.therapyai.data.local.models.CategoryItem;

@Database(entities = {
        CardItem.class,
        CategoryItem.class,
//        DataEntry.class,
//        Profile.class,
//        Recording.class
        }, version = 1)
public abstract class AppDatabase extends RoomDatabase {
    public abstract CardDao cardDao();
    public abstract CategoryDao categoryDao();
//    public abstract DataEntryDao dataEntryDao();
//    public abstract ProfileDao profileDao();
//    public abstract RecordingDao recordingDao();
}
