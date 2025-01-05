package com.example.therapyai.data.local;

public interface AuthCallback {
    void onAuthSuccess();
    void onAuthFailure();
    void onAuthError(Exception e);
}
