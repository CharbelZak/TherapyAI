package com.example.therapyai.data.repository;

import com.example.therapyai.data.remote.FirestoreService;

import java.util.List;

public class DataRepository {
    private static DataRepository instance;
    private FirestoreService firestoreService;

    private DataRepository() {
        firestoreService = new FirestoreService();
    }

    public static DataRepository getInstance() {
        if (instance == null) {
            instance = new DataRepository();
        }
        return instance;
    }

    public List<String> searchRecords(String query) {
        return firestoreService.searchDatabase(query);
    }
}
