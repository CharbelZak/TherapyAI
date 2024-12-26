package com.example.therapyai.userService;

public interface AuthCallback {
    void onAuthSuccess();
    void onAuthFailure();
    void onAuthError(Exception e);
}
