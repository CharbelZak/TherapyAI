package com.example.therapyai.data.repository;

import com.example.therapyai.data.local.models.User;
import com.example.therapyai.data.remote.AuthService;

public class AuthRepository {

    private static AuthRepository instance;
    private AuthService authService;

    private AuthRepository() {
        authService = new AuthService(); // or inject
    }

    public static AuthRepository getInstance() {
        if (instance == null) {
            instance = new AuthRepository();
        }
        return instance;
    }

    public User signIn(String email, String password) {
        return authService.signIn(email, password);
    }

    public User signUp(String email, String password, String displayName) {
        return authService.signUp(email, password, displayName);
    }

    public boolean resetPassword(String email) {
        return authService.resetPassword(email);
    }

    public boolean validateSavedCredentials(String uid, String token) {
        return authService.validateSavedCredentials(uid, token);
    }
}

