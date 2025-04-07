package com.example.therapyai.data.remote.models;

import com.google.gson.annotations.SerializedName;
import java.util.Date;

public class ProcessedDataEntry {
    @SerializedName("id")
    private String id;

    @SerializedName("title")
    private String title;

    @SerializedName("description")
    private String description;

    @SerializedName("created_at")
    private Date createdAt;

    @SerializedName("processed_at")
    private Date processedAt;

    @SerializedName("status")
    private String status; // "PENDING", "PROCESSED", "VIEWED"

    @SerializedName("content")
    private String content;

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    // Getters and setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }

    public Date getProcessedAt() { return processedAt; }
    public void setProcessedAt(Date processedAt) { this.processedAt = processedAt; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}