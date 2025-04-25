package com.example.therapyai.data.remote.models;

import java.util.List;

// This class wraps the response for the detail screen API call
public class SessionDetailsForEditingResponse {
    private SessionMetadata metadata;
    private List<SessionTranscriptResponse> transcript;

    // Getters and Setters
    public SessionMetadata getMetadata() { return metadata; }
    public void setMetadata(SessionMetadata metadata) { this.metadata = metadata; }
    public List<SessionTranscriptResponse> getTranscript() { return transcript; }
    public void setTranscript(List<SessionTranscriptResponse> transcript) { this.transcript = transcript; }
}