package com.example.therapyai.data.remote.models;

public class DeviceRegistrationRequest {
    final String token;
    final String platform;
    final String userId;
    final String userType;

    public DeviceRegistrationRequest(String token,
                                     String platform,
                                     String userId,
                                     String userType) {
        this.token = token;
        this.platform = platform;
        this.userId = userId;
        this.userType = userType;
    }
    // Add getters if needed by TherapyApiImpl mock logging
    public String getUserId() { return userId; }
    public String getToken() { return token; }
}

