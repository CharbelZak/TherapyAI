package com.example.therapyai.data.local.models;

import java.util.Objects;

public class FinalTranscriptEntry {
    private String therapistSentence;
    private String therapistSentenceTime;
    private String patientSentence;
    private String patientSentenceTime;
    private SentimentScore sentimentScore;

    public FinalTranscriptEntry(String therapistSentence, String therapistSentenceTime, String patientSentence, String patientSentenceTime, SentimentScore sentimentScore) {
        this.therapistSentence = therapistSentence;
        this.therapistSentenceTime = therapistSentenceTime;
        this.patientSentence = patientSentence;
        this.patientSentenceTime = patientSentenceTime;
        this.sentimentScore = sentimentScore;
    }

    public String getTherapistSentence() { return therapistSentence; }
    public String getTherapistSentenceTime() { return therapistSentenceTime; }
    public String getPatientSentence() { return patientSentence; }
    public String getPatientSentenceTime() { return patientSentenceTime; }
    public SentimentScore getSentimentScore() { return sentimentScore; }

    public void setTherapistSentence(String therapistSentence) { this.therapistSentence = therapistSentence; }
    public void setTherapistSentenceTime(String therapistSentenceTime) { this.therapistSentenceTime = therapistSentenceTime; }
    public void setPatientSentence(String patientSentence) { this.patientSentence = patientSentence; }
    public void setPatientSentenceTime(String patientSentenceTime) { this.patientSentenceTime = patientSentenceTime; }
    public void setSentimentScore(SentimentScore sentimentScore) { this.sentimentScore = sentimentScore; }

    public float getTimestampInSeconds() {
        try {
            String timeStr = (patientSentenceTime != null && !patientSentenceTime.isEmpty()) ? patientSentenceTime : therapistSentenceTime;
            if (timeStr == null || timeStr.isEmpty()) return -1f;

            // TODO: Adapt parsing logic based on actual format
            String[] parts = timeStr.split(":");
            if (parts.length == 3) {
                int hours = Integer.parseInt(parts[0]);
                int minutes = Integer.parseInt(parts[1]);
                int seconds = Integer.parseInt(parts[2]);
                return hours * 3600 + minutes * 60 + seconds;
            } else if (parts.length == 2) { // mm:ss
                int minutes = Integer.parseInt(parts[0]);
                int seconds = Integer.parseInt(parts[1]);
                return minutes * 60 + seconds;
            } else {
                return Float.parseFloat(timeStr);
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return -1f;
        }
    }


    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        FinalTranscriptEntry that = (FinalTranscriptEntry) o;
        return Objects.equals(therapistSentence, that.therapistSentence) && Objects.equals(therapistSentenceTime, that.therapistSentenceTime) && Objects.equals(patientSentence, that.patientSentence) && Objects.equals(patientSentenceTime, that.patientSentenceTime) && Objects.equals(sentimentScore, that.sentimentScore);
    }

    @Override
    public int hashCode() {
        return Objects.hash(therapistSentence, therapistSentenceTime, patientSentence, patientSentenceTime, sentimentScore);
    }
}