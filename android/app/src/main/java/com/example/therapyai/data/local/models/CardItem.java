package com.example.therapyai.data.local.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.annotation.NonNull;

@Entity(tableName = "cards")
public class CardItem {
    @PrimaryKey(autoGenerate = true)
    private long id; // unique ID, idk if needed
    private String title;
    private String description;
    private String category;
    private boolean isSelected;
    private int position;

    public CardItem(String title, String description, String category) {
        this.title = title;
        this.description = description;
        this.category = category;
    }

    // Getters and setters
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public boolean isSelected() { return isSelected; }
    public void setSelected(boolean selected) { isSelected = selected; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}
