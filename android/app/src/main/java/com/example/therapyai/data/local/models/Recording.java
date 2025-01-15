package com.example.therapyai.data.local.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.annotation.NonNull;

// can be either audio or video or whatever, for now its here for ordering sake
@Entity(tableName = "recordings")
public class Recording {
    @PrimaryKey
    @NonNull
    private String id;
    private String localPath;
    private String remoteUrl;
    private long size;
    private String format;



    public Recording(@NonNull String id, String localPath, String remoteUrl, long size, String format) {
        this.id = id;
        this.localPath = localPath;
        this.remoteUrl = remoteUrl;
        this.size = size;
        this.format = format;
    }

    public String getId() { return id; }
    public String getLocalPath() { return localPath; }
    public String getRemoteUrl() { return remoteUrl; }
    public long getSize() { return size; }
    public String getFormat() { return format; }
}
