package com.example.therapyai.data.remote;

import android.util.Log;

import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.SessionManager;
import com.google.firebase.messaging.FirebaseMessaging;

import java.io.IOException;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DeviceRegistrationManager {
    private static final String TAG = "DeviceRegistration";
    private static DeviceRegistrationManager instance;
    private final TherapyApiService apiService;

    private DeviceRegistrationManager() {
        apiService = ApiServiceProvider.getInstance();
    }

    public static synchronized DeviceRegistrationManager getInstance() {
        if (instance == null) {
            instance = new DeviceRegistrationManager();
        }
        return instance;
    }

    public void registerDevice() {
        if (SessionManager.getInstance().getUserType() == null) {
            Log.d(TAG, "User not logged in, skipping device registration");
            return;
        }

        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        Log.w(TAG, "Fetching FCM registration token failed", task.getException());
                        return;
                    }

                    // Get token
                    String token = task.getResult();
                    Log.d(TAG, "FCM Token: " + token);

                    // Register with server
                    sendRegistrationToServer(token);
                });
    }

    private void sendRegistrationToServer(String fcmToken) {
        String authToken = EphemeralPrefs.getInstance().getSessionToken();
        if (authToken == null) {
            Log.d(TAG, "No auth token available, skipping device registration");
            return;
        }

        // Create a device registration model
        DeviceRegistrationRequest request = new DeviceRegistrationRequest(fcmToken, "ANDROID");

        apiService.registerDevice("Bearer " + authToken, request)
                .enqueue(new Callback<Void>() {
                    @Override
                    public void onResponse(Call<Void> call, Response<Void> response) {
                        if (response.isSuccessful()) {
                            Log.d(TAG, "Device registered successfully");
                        } else {
                            Log.e(TAG, "Failed to register device: " + response.code());
                        }
                    }

                    @Override
                    public void onFailure(Call<Void> call, Throwable t) {
                        Log.e(TAG, "Network error when registering device", t);
                    }
                });
    }

    // Device registration model class
    public static class DeviceRegistrationRequest {
        private final String token;
        private final String platform;

        public DeviceRegistrationRequest(String token, String platform) {
            this.token = token;
            this.platform = platform;
        }
    }
}