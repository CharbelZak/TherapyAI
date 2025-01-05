package com.example.therapyai.data.models;

public class DataEntry {
    private String id;        // email? ID?
    private String title;
    private String summary;
    private String notes;
    private String profileId;  // if associated with a specific user; null/empty if none

    // Constructors, getters, and setters
    public DataEntry(String id, String title, String summary, String notes, String profileId) {
        this.id = id;
        this.title = title;
        this.summary = summary;
        this.notes = notes;
        this.profileId = profileId;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getSummary() { return summary; }
    public String getNotes() { return notes; }
    public String getProfileId() { return profileId; }
}
