package com.example.therapyai.data.remote;


import android.util.Log;

import com.example.therapyai.data.remote.models.AudioDataResponse;
import com.example.therapyai.data.remote.models.DataEntryResponse;
import com.example.therapyai.data.remote.models.FormSubmissionRequest;
import com.example.therapyai.data.remote.models.LoginRequest;
import com.example.therapyai.data.remote.models.LoginResponse;
import com.example.therapyai.data.remote.models.PasswordChangeRequest;
import com.example.therapyai.data.remote.models.PasswordResetResponse;
import com.example.therapyai.data.remote.models.ProfileResponse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class TherapyApiImpl {
    private static TherapyApiImpl instance;
    private final TherapyApiService apiService;
    private final boolean useMockData;
    private final Executor executor;

    private TherapyApiImpl(TherapyApiService apiService, boolean useMockData) {
        this.apiService = apiService;
        this.useMockData = useMockData;
        this.executor = Executors.newFixedThreadPool(2);
    }

    public static synchronized TherapyApiImpl getInstance(boolean useMockData) {
        if (instance == null) {
            instance = new TherapyApiImpl(ApiServiceProvider.getInstance(), useMockData);
        }
        return instance;
    }

    public interface ApiCallback<T> {
        void onSuccess(T result);
        void onError(String error);
    }

    public void login(String email, String password, ApiCallback<LoginResponse> callback) {
        executor.execute(() -> {
            if (useMockData) {
                callback.onSuccess(getMockLoginResponse());
                return;
            }

            try {
                LoginRequest request = new LoginRequest();
                request.setEmail(email);
                request.setPassword(password);

                LoginResponse response = apiService.login(request).execute().body();
                if (response != null) {
                    callback.onSuccess(response);
                } else {
                    callback.onError("Invalid credentials");
                }
            } catch (Exception e) {
                callback.onError("Login failed: " + e.getMessage());
            }
        });
    }

    public void forgotPassword(String email, ApiCallback<PasswordResetResponse> callback) {
        executor.execute(() -> {
            if (useMockData) {
                callback.onSuccess(getMockPasswordResetResponse());
                return;
            }

            try {
                PasswordResetResponse response = apiService.forgotPassword(email).execute().body();
                if (response != null) {
                    callback.onSuccess(response);
                } else {
                    callback.onError("Failed to process request");
                }
            } catch (Exception e) {
                callback.onError("Password reset failed: " + e.getMessage());
            }
        });
    }

    public void changePassword(String token, String secToken, String newPassword,
                               ApiCallback<PasswordResetResponse> callback) {
        executor.execute(() -> {
            if (useMockData) {
                callback.onSuccess(getMockPasswordResetResponse());
                return;
            }

            try {
                PasswordChangeRequest request = new PasswordChangeRequest();
                request.setTokenSec(secToken);
                request.setNewPassword(newPassword);

                PasswordResetResponse response = apiService
                        .changePassword("Bearer " + token, request)
                        .execute()
                        .body();

                if (response != null) {
                    callback.onSuccess(response);
                } else {
                    callback.onError("Failed to change password");
                }
            } catch (Exception e) {
                callback.onError("Password change failed: " + e.getMessage());
            }
        });
    }

    public void getSessionAudio(String token, String sessionId,
                                ApiCallback<AudioDataResponse> callback) {
        executor.execute(() -> {
            if (useMockData) {
                callback.onSuccess(getMockAudioResponse());
                return;
            }

            try {
                AudioDataResponse response = apiService
                        .getSessionAudio("Bearer " + token, sessionId)
                        .execute()
                        .body();

                if (response != null) {
                    callback.onSuccess(response);
                } else {
                    callback.onError("Failed to fetch audio");
                }
            } catch (Exception e) {
                callback.onError("Audio fetch failed: " + e.getMessage());
            }
        });
    }

    public void submitSessionData(String token, String formData, String signature,
                                  byte[] audioData, ApiCallback<PasswordResetResponse> callback) {
        executor.execute(() -> {
            if (useMockData) {
                callback.onSuccess(getMockPasswordResetResponse());
                return;
            }

            try {
                FormSubmissionRequest request = new FormSubmissionRequest();
                request.setFormData(formData);
                request.setSignature(signature);
                request.setAudioData(audioData);

                PasswordResetResponse response = apiService
                        .submitSessionData("Bearer " + token, request)
                        .execute()
                        .body();

                if (response != null) {
                    callback.onSuccess(response);
                } else {
                    callback.onError("Failed to submit session data");
                }
            } catch (Exception e) {
                callback.onError("Session submission failed: " + e.getMessage());
            }
        });
    }


    public void searchProfiles(String query, ApiCallback<List<ProfileResponse>> callback) {
        executor.execute(() -> {
            if (useMockData) {
                Log.d("TherapyApiImpl", "Using mock Profile for search");
                Log.d("TherapyApiImpl", "Query: " + query);
                Log.d("TherapyApiImpl", "Callback: " + callback);
                Log.d("TherapyApiImpl", "Mock Profile entries: " + getMockDataEntries(query));
                callback.onSuccess(getMockProfiles(query));
                return;
            }

            try {
                List<ProfileResponse> response = apiService.searchProfiles(query).execute().body();
                if (response != null) {
                    callback.onSuccess(response);
                } else {
                    callback.onError("Empty response from server");
                }
            } catch (Exception e) {
                callback.onError("Failed to fetch profiles: " + e.getMessage());
            }
        });
    }

    public void searchDataEntries(String query, ApiCallback<List<DataEntryResponse>> callback) {
        executor.execute(() -> {
            if (useMockData) {
                Log.d("TherapyApiImpl", "Using mock data for search");
                Log.d("TherapyApiImpl", "Query: " + query);
                Log.d("TherapyApiImpl", "Callback: " + callback);
                Log.d("TherapyApiImpl", "Mock data entries: " + getMockDataEntries(query));
                callback.onSuccess(getMockDataEntries(query));
                return;
            }

            try {
                List<DataEntryResponse> response = apiService.searchDataEntries(query).execute().body();
                if (response != null) {
                    callback.onSuccess(response);
                } else {
                    callback.onError("Empty response from server");
                }
            } catch (Exception e) {
                callback.onError("Failed to fetch data entries: " + e.getMessage());
            }
        });
    }



    // Mock data generators
    private List<ProfileResponse> getMockProfiles(String query) {
        List<ProfileResponse> mockProfiles = new ArrayList<>();
        // Add mock profile data
        for (int i = 1; i <= 5; i++) {
            ProfileResponse profile = new ProfileResponse();
            profile.setId("mock_" + i);
            profile.setName("Therapist " + i);
            profile.setPictureUrl("https://example.com/pic" + i + ".jpg");
            profile.setAge(30 + i);
            profile.setNationalId("1234567" + i);
            profile.setDataEntryIds(new ArrayList<>());
            profile.setPosition(i);
            mockProfiles.add(profile);
        }
        return mockProfiles;
    }

    private List<DataEntryResponse> getMockDataEntries(String query) {
        List<DataEntryResponse> mockEntries = new ArrayList<>();
        // Add mock data entries
        for (int i = 1; i <= 5; i++) {
            DataEntryResponse entry = new DataEntryResponse();
            entry.setId("entry_" + i);
            entry.setTitle("Entry " + i);
            entry.setDescription("Description for entry " + i);
            entry.setDate("2024-01-" + (10 + i));
            mockEntries.add(entry);
        }
        return mockEntries;
    }
    private LoginResponse getMockLoginResponse() {
        LoginResponse response = new LoginResponse();
        response.setToken("mock_token_123");
        response.setUserId("mock_user_1");
        response.setRole("THERAPIST");
        return response;
    }

    private PasswordResetResponse getMockPasswordResetResponse() {
        PasswordResetResponse response = new PasswordResetResponse();
        response.setSuccess(true);
        response.setMessage("Operation completed successfully");
        return response;
    }

    private AudioDataResponse getMockAudioResponse() {
        AudioDataResponse response = new AudioDataResponse();
        response.setAudioUrl("https://mock.audio.url/session123.mp3");
        response.setAudioData(new byte[1024]); // Mock audio data
        Map<String, String> metadata = new HashMap<>();
        metadata.put("duration", "300");
        metadata.put("format", "mp3");
        response.setMetadata(metadata);
        return response;
    }
}
