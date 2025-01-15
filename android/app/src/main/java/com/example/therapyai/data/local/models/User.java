package com.example.therapyai.data.local.models;

public class User {
    private String uid;         // Unique user ID (Firebase or israeli id or whatever)
    private String email;
    private String displayName;
    private boolean isRemembered;
    private Profile profile;

    public User(String uid, String email, String displayName, boolean isRemembered) {
        this.uid = uid;
        this.email = email;
        this.displayName = displayName;
        this.isRemembered = isRemembered;
    }

    public String getUid() { return uid; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public boolean isRemembered() { return isRemembered; }
}

