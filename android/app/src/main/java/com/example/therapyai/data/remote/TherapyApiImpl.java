package com.example.therapyai.data.remote;


import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.SessionManager;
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


import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Single class that holds all API calls using Retrofit.
 * Switches between mock data (if useMockData == true) or real server calls (if false).
 */
public class TherapyApiImpl {

    private static TherapyApiImpl instance;
    private final TherapyApiService apiService;
    private final boolean useMockData;

    // Private constructor
    private TherapyApiImpl(TherapyApiService apiService, boolean useMockData) {
        this.apiService = apiService;
        this.useMockData = useMockData;
    }

    /**
     * Singleton accessor. If useMockData is true, returns mock-enabled instance.
     */
    public static synchronized TherapyApiImpl getInstance(boolean useMockData) {
        if (instance == null) {
            // The ApiServiceProvider should build your Retrofit + create TherapyApiService
            instance = new TherapyApiImpl(ApiServiceProvider.getInstance(), useMockData);
        }
        return instance;
    }

    // ----------------------------------------------------------------
    // Callback interface for all calls
    // ----------------------------------------------------------------
    public interface ApiCallback<T> {
        void onSuccess(T result);
        void onError(String error);
    }

    // ----------------------------------------------------------------
    // AUTH: login
    // ----------------------------------------------------------------
    public void loginUser(String username, String password, ApiCallback<LoginResponse> callback) {
        if (useMockData) {
            callback.onSuccess(getMockLoginResponse(username));
            return;
        }

        LoginRequest request = new LoginRequest(username, password);
        apiService.login(request).enqueue(new Callback<LoginResponse>() {
            @Override
            public void onResponse(Call<LoginResponse> call, Response<LoginResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onError("Login failed: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<LoginResponse> call, Throwable t) {
                callback.onError("Network error (login): " + t.getMessage());
            }
        });
    }

    // ----------------------------------------------------------------
    // AUTH: forgotPassword
    // ----------------------------------------------------------------
    public void forgotPassword(String email, ApiCallback<PasswordResetResponse> callback) {
        if (useMockData) {
            callback.onSuccess(getMockPasswordResetResponse());
            return;
        }

        apiService.forgotPassword(email).enqueue(new Callback<PasswordResetResponse>() {
            @Override
            public void onResponse(Call<PasswordResetResponse> call, Response<PasswordResetResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onError("forgotPassword failed: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<PasswordResetResponse> call, Throwable t) {
                callback.onError("Network error (forgotPassword): " + t.getMessage());
            }
        });
    }

    // ----------------------------------------------------------------
    // AUTH: changePassword
    // ----------------------------------------------------------------
    public void changePassword(String token, String secToken, String newPassword,
                               ApiCallback<PasswordResetResponse> callback) {
        if (useMockData) {
            callback.onSuccess(getMockPasswordResetResponse());
            return;
        }

        PasswordChangeRequest request = new PasswordChangeRequest();
        request.setTokenSec(secToken);
        request.setNewPassword(newPassword);

        apiService.changePassword("Bearer " + token, request)
                .enqueue(new Callback<PasswordResetResponse>() {
                    @Override
                    public void onResponse(Call<PasswordResetResponse> call, Response<PasswordResetResponse> response) {
                        if (response.isSuccessful() && response.body() != null) {
                            callback.onSuccess(response.body());
                        } else {
                            callback.onError("changePassword failed: " + response.code());
                        }
                    }

                    @Override
                    public void onFailure(Call<PasswordResetResponse> call, Throwable t) {
                        callback.onError("Network error (changePassword): " + t.getMessage());
                    }
                });
    }

    // ----------------------------------------------------------------
    // SESSIONS: getSessionAudio
    // ----------------------------------------------------------------
    public void getSessionAudio(String token, String sessionId, ApiCallback<AudioDataResponse> callback) {
        if (useMockData) {
            callback.onSuccess(getMockAudioResponse());
            return;
        }

        apiService.getSessionAudio("Bearer " + token, sessionId)
                .enqueue(new Callback<AudioDataResponse>() {
                    @Override
                    public void onResponse(Call<AudioDataResponse> call, Response<AudioDataResponse> response) {
                        if (response.isSuccessful() && response.body() != null) {
                            callback.onSuccess(response.body());
                        } else if (response.code() == 401) {
                            // By now, the Authenticator has tried and failed to refresh
                            // => Force user logout or show re-login flow
                            SessionManager.getInstance().forceLogout();
                            callback.onError("Session expired. Please log in again.");
                        } else {
                            callback.onError("getSessionAudio failed: " + response.code());
                        }
                    }

                    @Override
                    public void onFailure(Call<AudioDataResponse> call, Throwable t) {
                        callback.onError("Network error (getSessionAudio): " + t.getMessage());
                    }
                });
    }

    // ----------------------------------------------------------------
    // SESSIONS: submitSessionData
    // ----------------------------------------------------------------
    public void submitSessionData(String token, String formData, String signature,
                                  byte[] audioData, ApiCallback<PasswordResetResponse> callback) {
        if (useMockData) {
            callback.onSuccess(getMockPasswordResetResponse());
            return;
        }

        FormSubmissionRequest request = new FormSubmissionRequest();
        request.setFormData(formData);
        request.setSignature(signature);
        request.setAudioData(audioData);

        apiService.submitSessionData("Bearer " + token, request)
                .enqueue(new Callback<PasswordResetResponse>() {
                    @Override
                    public void onResponse(Call<PasswordResetResponse> call, Response<PasswordResetResponse> response) {
                        if (response.isSuccessful() && response.body() != null) {
                            callback.onSuccess(response.body());
                        } else if (response.code() == 401) {
                            // By now, the Authenticator has tried and failed to refresh
                            // => Force user logout or show re-login flow
                            SessionManager.getInstance().forceLogout();
                            callback.onError("Session expired. Please log in again.");
                        } else {
                            callback.onError("submitSessionData failed: " + response.code());
                        }
                    }

                    @Override
                    public void onFailure(Call<PasswordResetResponse> call, Throwable t) {
                        callback.onError("Network error (submitSessionData): " + t.getMessage());
                    }
                });
    }

    // ----------------------------------------------------------------
    // SEARCH: Profiles
    // ----------------------------------------------------------------
    public void searchProfiles(String query, ApiCallback<List<ProfileResponse>> callback) {
        if (useMockData) {
            Log.d("TherapyApiImpl", "Using mock data for searchProfiles.");
            callback.onSuccess(getMockProfiles(query));
            return;
        }

        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            callback.onError("No token found. Please log in.");
            return;
        }

        apiService.searchProfiles("Bearer " + token, query).enqueue(new Callback<List<ProfileResponse>>() {
            @Override
            public void onResponse(Call<List<ProfileResponse>> call, Response<List<ProfileResponse>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else if (response.code() == 401) {
                    // By now, the Authenticator has tried and failed to refresh
                    // => Force user logout or show re-login flow
                    SessionManager.getInstance().forceLogout();
                    callback.onError("Session expired. Please log in again.");
                } else {
                    callback.onError("searchProfiles failed: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<List<ProfileResponse>> call, Throwable t) {
                callback.onError("Network error (searchProfiles): " + t.getMessage());
            }
        });
    }

    // ----------------------------------------------------------------
    // SEARCH: Data Entries
    // ----------------------------------------------------------------
    public void searchDataEntries(String query, ApiCallback<List<DataEntryResponse>> callback) {
        if (useMockData) {
            Log.d("TherapyApiImpl", "Using mock data for searchDataEntries.");
            callback.onSuccess(getMockDataEntries(query));
            return;
        }

        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            callback.onError("No token found. Please log in.");
            return;
        }

        apiService.searchDataEntries("Bearer " + token, query).enqueue(new Callback<List<DataEntryResponse>>() {
            @Override
            public void onResponse(Call<List<DataEntryResponse>> call, Response<List<DataEntryResponse>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else if (response.code() == 401) {
                    // By now, the Authenticator has tried and failed to refresh
                    // => Force user logout or show re-login flow
                    SessionManager.getInstance().forceLogout();
                    callback.onError("Session expired. Please log in again.");
                } else {
                    callback.onError("searchDataEntries failed: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<List<DataEntryResponse>> call, Throwable t) {
                callback.onError("Network error (searchDataEntries): " + t.getMessage());
            }
        });
    }

    // ================================================================
    // MOCK DATA UTILS
    // ================================================================


    private LoginResponse getMockLoginResponse(String username) {
        LoginResponse response = new LoginResponse();
        response.setToken("mock_token_123");
        response.setUserId("mock_user_1");
        if (username.startsWith("pa")){
            response.setUserType("PATIENT");
        } else {
            response.setUserType("THERAPIST");
        }
        response.setRefreshToken("mock_refresh_token_456");
        response.setToken("mock_token_123");
        return response;
    }

    private PasswordResetResponse getMockPasswordResetResponse() {
        PasswordResetResponse response = new PasswordResetResponse();
        response.setSuccess(true);
        response.setMessage("Operation completed successfully (mock)");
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

    private List<ProfileResponse> getMockProfiles(String query) {
        List<ProfileResponse> mockProfiles = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            ProfileResponse profile = new ProfileResponse();
            profile.setId("mockProfile_" + i);
            profile.setName("Patient " + i);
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
        for (int i = 1; i <= 5; i++) {
            DataEntryResponse entry = new DataEntryResponse();
            entry.setId("entry_" + i);
            entry.setName("random_name_" + i);
            entry.setTitle("Entry Title " + i);
            entry.setDescription("Description for entry " + i);
            entry.setDate("2024-01-" + (10 + i));
            entry.setPatientId("patient_" + i);
            entry.setTherapistId("therapist_" + i);
            // you can set more fields if needed
            mockEntries.add(entry);
        }
        return mockEntries;
    }
}

