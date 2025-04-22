package com.example.therapyai.data.remote.models;

import java.util.List;

public class ProfileResponse {
    private String id;
    private String name;
    private String lastName;
    private String email;
    private String dateOfBirth;
    private String nationalId;
    private String pictureUrl;
    private List<String> dataEntryIds;
    private List<SessionScores> sessionScores;

    // Getters
    public String getId() { return id; }
    public String getName() { return name; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getDateOfBirth() { return dateOfBirth; }
    public String getNationalId() { return nationalId; }
    public String getPictureUrl() { return pictureUrl; }
    public List<String> getDataEntryIds() { return dataEntryIds; }

    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public void setEmail(String email) { this.email = email; }
    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public void setPictureUrl(String pictureUrl) { this.pictureUrl = pictureUrl; }
    public void setDataEntryIds(List<String> dataEntryIds) { this.dataEntryIds = dataEntryIds; }

    public List<SessionScores> getSessionScores() { return sessionScores; }
    public void setSessionScores(List<SessionScores> sessionScores) { this.sessionScores = sessionScores; }

    public static class SessionScores {
        private String sessionId;
        private String date;
        private double positive;
        private double neutral;
        private double negative;

        // Getters and Setters
        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public String getDate() { return date; }
        public void setDate(String date) { this.date = date; }
        public double getPositive() { return positive; }
        public void setPositive(double positive) { this.positive = positive; }
        public double getNeutral() { return neutral; }
        public void setNeutral(double neutral) { this.neutral = neutral; }
        public double getNegative() { return negative; }
        public void setNegative(double negative) { this.negative = negative; }
    }
}