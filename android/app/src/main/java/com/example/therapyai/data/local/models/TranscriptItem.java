package com.example.therapyai.data.local.models;

public class TranscriptItem {
    private String speaker;
    private String text;
    private final String timestamp;

    private final String originalSpeaker;
    private final String originalText;

    public TranscriptItem(String speaker, String text, String timestamp) {
        this.speaker = speaker;
        this.text = text;
        this.timestamp = timestamp;
        this.originalSpeaker = speaker;
        this.originalText = text;
    }

    // Getters
    public String getSpeaker() { return speaker; }
    public String getText() { return text; }
    public String getTimestamp() { return timestamp; }
    public String getOriginalSpeaker() { return originalSpeaker; }
    public String getOriginalText() { return originalText; }

    public void setSpeaker(String speaker) { this.speaker = speaker; }
    public void setText(String text) { this.text = text; }

    public boolean hasChanged() {
        return !java.util.Objects.equals(speaker, originalSpeaker) ||
                !java.util.Objects.equals(text, originalText);
    }
}