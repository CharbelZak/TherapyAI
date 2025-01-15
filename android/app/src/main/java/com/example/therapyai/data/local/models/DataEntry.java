package com.example.therapyai.data.local.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.annotation.NonNull;
@Entity(tableName = "data_entries")
public class DataEntry {

    @PrimaryKey
    @NonNull
    private String id;        // email? ID?
    private String patientId;        // email? ID?
    private String title;
    private String summary;
    private String notes;
    private String profileId;  // if associated with a specific user; null/empty if none
    private int position;



    // Constructors, getters, and setters
    public DataEntry(String patientId, String title, String summary, String notes, String profileId) {
        this.patientId = patientId;
        this.title = title;
        this.summary = summary;
        this.notes = notes;
        this.profileId = profileId;
    }

    public void setId(@NonNull String id) { this.id = id; }
    public void setPatientId(String patientId) { this.patientId = patientId; }
    public void setTitle(String title) { this.title = title; }
    public void setSummary(String summary) { this.summary = summary; }
    public void setNotes(String notes) { this.notes = notes; }
    public void setProfileId(String profileId) { this.profileId = profileId; }



    @NonNull
    public String getId() { return id; }
    public String getPatientId() { return patientId; }
    public String getTitle() { return title; }
    public String getSummary() { return summary; }
    public String getNotes() { return notes; }
    public String getProfileId() { return profileId; }

    public int getPosition() {
        return position;
    }
    public void setPosition(int position) {
        this.position = position;
    }
}
