package com.example.therapyai.data.remote.models;

import com.example.therapyai.data.AudioGraphPoint;

import java.util.List;

public class DataEntryResponse {
    private String id;
    private String name;
    private String patientId;
    private String therapistId;
    private String title;        // for listing/search
    private String description;  // for listing/search
    private String date;
    private String sessionType; // for listing/search

    public void setId(String id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setPatientId(String patientId) {
        this.patientId = patientId;
    }

    public void setTherapistId(String therapistId) {
        this.therapistId = therapistId;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public void setSessionType(String sessionType) {
        this.sessionType = sessionType;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPatientId() {
        return patientId;
    }

    public String getTherapistId() {
        return therapistId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getDate() {
        return date;
    }

    public String getSessionType() {
        return sessionType;
    }
}
