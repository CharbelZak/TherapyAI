package com.example.therapyai.data.remote.models;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class SessionMetadata {

    @SerializedName("patient")
    private PatientInfo patient;

    @SerializedName("therapist")
    private TherapistInfo therapist;

    @SerializedName("timedNotes")
    private List<TimedNote> timedNotes;

    @SerializedName("generalNotes")
    private List<String> generalNotes;

    @SerializedName("summary")
    private String summary;

    @SerializedName("session_date")
    private String sessionDate; // e.g., "yyyy-MM-dd" or formatted string

    // --- Getters and Setters ---
    public PatientInfo getPatient() { return patient; }
    public void setPatient(PatientInfo patient) { this.patient = patient; }
    public TherapistInfo getTherapist() { return therapist; }
    public void setTherapist(TherapistInfo therapist) { this.therapist = therapist; }
    public List<TimedNote> getTimedNotes() { return timedNotes; }
    public void setTimedNotes(List<TimedNote> timedNotes) { this.timedNotes = timedNotes; }
    public List<String> getGeneralNotes() { return generalNotes; }
    public void setGeneralNotes(List<String> generalNotes) { this.generalNotes = generalNotes; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getSessionDate() { return sessionDate; }
    public void setSessionDate(String sessionDate) { this.sessionDate = sessionDate; }

    // --- Inner Classes ---
    public static class PatientInfo {
        @SerializedName("id") private String id;
        @SerializedName("name") private String name;
        @SerializedName("email") private String email;
        @SerializedName("date_of_birth") private String dateOfBirth; // e.g., "yyyy-MM-dd"

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getDateOfBirth() { return dateOfBirth; }
        public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    }

    public static class TherapistInfo {
        @SerializedName("id") private String id;
        @SerializedName("name") private String name;
        @SerializedName("email") private String email;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
    }

    public static class TimedNote {
        @SerializedName("timestamp") private String timestamp; // e.g., "00:15:30"
        @SerializedName("content") private String content;

        public String getTimestamp() { return timestamp; }
        public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }
}