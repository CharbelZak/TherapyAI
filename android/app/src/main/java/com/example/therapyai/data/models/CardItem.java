package com.example.therapyai.data.models;

public class CardItem {
    private String title;
    private String description;
    private long id; // unique ID, if needed
    private boolean isSelected; // new

    public CardItem(String title, String description) {
        this.title = title;
        this.description = description;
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
}
