package com.example.therapyai.data.local.models;

import com.example.therapyai.data.remote.models.ProfileResponse;

import java.util.List;
import java.util.Objects;

public class Profile {

    private String id;
    private String fullName;
    private String email;
    private String dateOfBirth;
    private String pictureUrl;
    private List<SessionScores> sessionScores;

    public Profile(String id,
                   String fullName,
                   String email,
                   String dateOfBirth,
                   String pictureUrl,
                   List<SessionScores> sessionScores) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.dateOfBirth = dateOfBirth;
        this.pictureUrl = pictureUrl;
        this.sessionScores = sessionScores;
    }

    public Profile(String id,
                   String fullName,
                   String email,
                   String dateOfBirth,
                   String pictureUrl) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.dateOfBirth = dateOfBirth;
        this.pictureUrl = pictureUrl;
    }

    public String getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getDateOfBirth() { return dateOfBirth; }
    public String getPictureUrl() { return pictureUrl; }

    public void setId(String id) { this.id = id; }
    public void setFullName(String name) { this.fullName = fullName; }

    public void setEmail(String email) { this.email = email; }
    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public void setPictureUrl(String pictureUrl) { this.pictureUrl = pictureUrl; }

    public List<SessionScores> getSessionScores() { return sessionScores; }
    public void setSessionScores(List<SessionScores> sessionScores) { this.sessionScores = sessionScores; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Profile profile = (Profile) o;
        return
                Objects.equals(id, profile.id) &&
                Objects.equals(fullName, profile.fullName) &&
                Objects.equals(pictureUrl, profile.pictureUrl) &&
                Objects.equals(sessionScores, profile.sessionScores);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, fullName, pictureUrl, sessionScores);
    }

    public String toStringSession() {
        return  id + ", "
                + fullName + ", "
                + email + ", "
                + dateOfBirth + ", "
                ;
    }

    public static class SessionScores {
        private String sessionId;
        private String title;
        private String date;
        private String shortDescription; // first 10 characters of the summary
        private double positive;
        private double neutral;
        private double negative;

        public SessionScores(String sessionId,
                             String title,
                             String date,
                             String shortDescription,
                             double positive,
                             double neutral,
                             double negative) {
            this.sessionId = sessionId;
            this.title = title;
            this.date = date;
            this.shortDescription = shortDescription;
            this.positive = positive;
            this.neutral = neutral;
            this.negative = negative;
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