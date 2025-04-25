package com.example.therapyai.data.remote.models;


public class ProcessedDataEntryResponse {
    private String id; // Keep the unique ID
    private String patientName;
    private String sessionDate; // Store as String (e.g., "yyyy-MM-dd") or Date
    private String summaryPreview; // First part of the summary
    private String therapistId; // Needed for filtering in the backend or frontend

    // Getters and Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getPatientName() { return patientName; }
    public void setPatientName(String patientName) { this.patientName = patientName; }

    public String getSessionDate() { return sessionDate; }
    public void setSessionDate(String sessionDate) { this.sessionDate = sessionDate; }

    public String getSummaryPreview() { return summaryPreview; }
    public void setSummaryPreview(String summaryPreview) { this.summaryPreview = summaryPreview; }

    public String getTherapistId() { return therapistId; }
    public void setTherapistId(String therapistId) { this.therapistId = therapistId; }
}