package com.example.therapyai.data.local.models;

import java.io.File;

public class RecordingData {
    private final String audioFilePath;
    private final String notes;
    private final String summary;
    private final long timestamp;
    private final long duration;

    public RecordingData(String audioFilePath, String notes, String summary) {
        this.audioFilePath = audioFilePath;
        this.notes = notes;
        this.summary = summary;
        this.timestamp = System.currentTimeMillis();
        this.duration = calculateDuration();
    }

    private long calculateDuration() {
        File audioFile = new File(audioFilePath);
        // In a real implementation, you would get the actual duration
        // from the audio file metadata
        return audioFile.length() > 0 ? audioFile.length() / 1024 : 0;
    }

    // Getters
    public String getAudioFilePath() {
        return audioFilePath;
    }

    public String getNotes() {
        return notes;
    }

    public String getSummary() {
        return summary;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public long getDuration() {
        return duration;
    }

    // Method to convert the data to a format suitable for upload
    public String toJson() {
        // In a real implementation, use a proper JSON library like Gson
        return String.format(
                "{\"audioFilePath\":\"%s\",\"notes\":\"%s\",\"summary\":\"%s\"," +
                        "\"timestamp\":%d,\"duration\":%d}",
                audioFilePath, notes, summary, timestamp, duration
        );
    }
}