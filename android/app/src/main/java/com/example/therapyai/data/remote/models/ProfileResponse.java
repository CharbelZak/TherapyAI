package com.example.therapyai.data.remote.models;

import java.util.List;

public class ProfileResponse {
    private String id;
    private String fullName;
    private String email;
    private String dateOfBirth;
    private String pictureUrl;
    private List<SessionScores> sessionScores;

    // Getters
    public String getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getDateOfBirth() { return dateOfBirth; }
    public String getPictureUrl() { return pictureUrl; }


    public void setId(String id) { this.id = id; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setEmail(String email) { this.email = email; }
    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public void setPictureUrl(String pictureUrl) { this.pictureUrl = pictureUrl; }
    public List<SessionScores> getSessionScores() { return sessionScores; }
    public void setSessionScores(List<SessionScores> sessionScores) { this.sessionScores = sessionScores; }

    public static class SessionScores {
        private String sessionId;
        private String title;
        private String date;
        private String shortDescription; // first 10 characters of the summary
        private double positive;
        private double neutral;
        private double negative;

        public SessionScores(String sessionId, String title, String date, String substring, double pos, double neu, double neg) {
            this.sessionId = sessionId;
            this.title = title;
            this.date = date;
            this.shortDescription = substring;
            this.positive = pos;
            this.neutral = neu;
            this.negative = neg;
        }

        // Getters and Setters
        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDate() { return date; }
        public void setDate(String date) { this.date = date; }
        public String getShortDescription() { return shortDescription; }

        public void setShortDescription(String shortDescription) { this.shortDescription = shortDescription; }
        public double getPositive() { return positive; }
        public void setPositive(double positive) { this.positive = positive; }
        public double getNeutral() { return neutral; }
        public void setNeutral(double neutral) { this.neutral = neutral; }
        public double getNegative() { return negative; }
        public void setNegative(double negative) { this.negative = negative; }
    }
}