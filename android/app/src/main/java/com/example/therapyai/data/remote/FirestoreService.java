package com.example.therapyai.data.remote;

// for firestore operations, might be redundant

import com.example.therapyai.data.local.models.User;

import java.util.List;

public class FirestoreService {

    // Mock searching of "medical records" or user data
    public List<String> searchDatabase(String query) {
        // e.g. connect to Firestore, run a query
        // Mock return
        return List.of("record1", "record2");
    }

    public User fetchUserProfile(String uid) {
        // Real: Firestore doc reference for "users/{uid}"
        // Mock
        return new User(uid, "mock@example.com", "Mock Name", true);
    }
}

