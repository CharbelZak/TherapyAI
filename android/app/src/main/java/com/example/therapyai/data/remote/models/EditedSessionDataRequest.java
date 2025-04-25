package com.example.therapyai.data.remote.models;

import java.util.List;

// This class wraps the data sent when submitting revisions
public class EditedSessionDataRequest {
    private List<SessionTranscriptResponse> transcript;
    private String summary;

    public EditedSessionDataRequest(List<SessionTranscriptResponse> transcript, String summary) {
        this.transcript = transcript;
        this.summary = summary;
    }

    // Getters (Setters might not be needed if only used for sending)
    public List<SessionTranscriptResponse> getTranscript() { return transcript; }
    public String getSummary() { return summary; }
}