package com.example.therapyai.data.local.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.annotation.NonNull;

@Entity(tableName = "notes")
public class Note { //TODO: idk if this is needed
    @PrimaryKey(autoGenerate = true)
    private long id;
}
