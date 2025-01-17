package com.example.therapyai.data.remote;

import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiServiceProvider {
    private static TherapyApiService instance;
    private static final String BASE_URL = "https://www.ThrapeyAPI.com/"; // TODO: replace with real URL


    public static synchronized TherapyApiService getInstance() {
        if (instance == null) {
            // Create Retrofit instance
            Retrofit retrofit = new Retrofit.Builder()
                    .baseUrl(BASE_URL)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();

            instance = retrofit.create(TherapyApiService.class);
        }
        return instance;
    }
}

