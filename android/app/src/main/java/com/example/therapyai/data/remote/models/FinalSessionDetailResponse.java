package com.example.therapyai.data.remote.models;

import java.util.List;

// TODO: This structure should mirror the JSON provided in the prompt
//       we are using nested classes for clarity corresponding to JSON structure
public class FinalSessionDetailResponse {

    private String sessionId;
    private String therapist_name;
    private String therapist_email;
    private String patient_id;
    private String patient_name;
    private String patient_email;
    private String patient_date_of_birth;
    private String treatment_date;
    private List<TimedNoteEntry> timed_notes;
    private List<String> generalNotes;
    private String summary;

    private double positive;
    private double neutral;
    private double negative;


    private List<SentimentScoreEntry> sentiment_scores;

    // Nested class for Timed Notes Entries
    public static class TimedNoteEntry {
        private String time;
        private String note;

        public String getTime() { return time; }
        public void setTime(String time) { this.time = time; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
    }

    // Nested class for Sentiment Score Entries (Transcript)
    public static class SentimentScoreEntry {
        // Naming matches the JSON keys exactly
        private String therapist_sentence;
        private String therapist_sentence_time;
        private String patient_sentence;
        private String patient_sentence_time;
        private double positive;
        private double neutral;
        private double negative;

        public String getTherapist_sentence() { return therapist_sentence; }
        public void setTherapist_sentence(String therapist_sentence) { this.therapist_sentence = therapist_sentence; }
        public String getTherapist_sentence_time() { return therapist_sentence_time; }
        public void setTherapist_sentence_time(String therapist_sentence_time) { this.therapist_sentence_time = therapist_sentence_time; }
        public String getPatient_sentence() { return patient_sentence; }
        public void setPatient_sentence(String patient_sentence) { this.patient_sentence = patient_sentence; }
        public String getPatient_sentence_time() { return patient_sentence_time; }
        public void setPatient_sentence_time(String patient_sentence_time) { this.patient_sentence_time = patient_sentence_time; }
        public double getPositive() { return positive; }
        public void setPositive(double positive) { this.positive = positive; }
        public double getNeutral() { return neutral; }
        public void setNeutral(double neutral) { this.neutral = neutral; }
        public double getNegative() { return negative; }
        public void setNegative(double negative) { this.negative = negative; }
    }

    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getTherapist_name() { return therapist_name; }
    public void setTherapist_name(String therapist_name) { this.therapist_name = therapist_name; }
    public String getTherapist_email() { return therapist_email; }
    public void setTherapist_email(String therapist_email) { this.therapist_email = therapist_email; }
    public String getPatient_id() { return patient_id; }
    public void setPatient_id(String patient_id) { this.patient_id = patient_id; }
    public String getPatient_name() { return patient_name; }
    public void setPatient_name(String patient_name) { this.patient_name = patient_name; }
    public String getPatient_email() { return patient_email; }
    public void setPatient_email(String patient_email) { this.patient_email = patient_email; }
    public String getTreatment_date() { return treatment_date; }
    public String getPatient_date_of_birth() { return patient_date_of_birth; }
    public void setPatient_date_of_birth(String patient_date_of_birth) { this.patient_date_of_birth = patient_date_of_birth; }
    public void setTreatment_date(String treatment_date) { this.treatment_date = treatment_date; }

    public List<TimedNoteEntry> getTimedNotes() {
        return timed_notes;
    }

    public void setTimedNotes(List<TimedNoteEntry> timed_notes) {
        this.timed_notes = timed_notes;
    }

    public List<String> getGeneralNotes() {
        return generalNotes;
    }

    public void setGeneralNotes(List<String> generalNotes) {
        this.generalNotes = generalNotes;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public double getPositive() { return positive; }
    public void setPositive(double positive) { this.positive = positive; }
    public double getNeutral() { return neutral; }
    public void setNeutral(double neutral) { this.neutral = neutral; }
    public double getNegative() { return negative; }
    public void setNegative(double negative) { this.negative = negative; }

    public List<SentimentScoreEntry> getSentiment_scores() { return sentiment_scores; }
    public void setSentiment_scores(List<SentimentScoreEntry> sentiment_scores) { this.sentiment_scores = sentiment_scores; }
}