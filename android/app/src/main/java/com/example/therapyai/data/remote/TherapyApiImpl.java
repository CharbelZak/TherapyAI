package com.example.therapyai.data.remote;


import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.remote.models.AudioDataResponse;
import com.example.therapyai.data.remote.models.DataEntryResponse;
import com.example.therapyai.data.remote.models.DeviceRegistrationRequest;
import com.example.therapyai.data.remote.models.LoginRequest;
import com.example.therapyai.data.remote.models.LoginResponse;
import com.example.therapyai.data.remote.models.PasswordChangeRequest;
import com.example.therapyai.data.remote.models.PasswordResetResponse;
import com.example.therapyai.data.remote.models.ProcessedDataEntry;
import com.example.therapyai.data.remote.models.ProfileResponse;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.data.repository.NotificationRepository;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Single class that holds all API calls using Retrofit.
 * Switches between mock data (if useMockData == true) or real server calls (if false).
 */
public class TherapyApiImpl {

    private static final String TAG = "TherapyApiImpl";
    private static final String MOCK_TAG = "TherapyApiImpl_Mock";
    private static TherapyApiImpl instance;
    private final TherapyApiService apiService;
    private final boolean useMockData;
    private final Handler mockHandler = new Handler(Looper.getMainLooper());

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

    //TODO; change to this in calls to slim the code and follow DRY.
    /**
     * Creates a standard Retrofit Callback that delegates to our simpler ApiCallback.
     * Handles common success/error checking and logging.
     *
     * @param customCallback The ApiCallback to notify upon completion or error.
     * @param methodName     The name of the API method being called (for logging).
     * @param <T>            The type of the expected successful response body.
     * @return A configured Retrofit Callback.
     */
    private <T> Callback<T> createRetrofitCallback(final ApiCallback<T> customCallback, final String methodName) {
        return new Callback<T>() {
            @Override
            public void onResponse(Call<T> call, Response<T> response) {
                // Check if the Response was successful (HTTP 200-299)
                if (response.isSuccessful()) {
                    customCallback.onSuccess(response.body());
                } else {
                    // The request was made, but the server returned an error status code (3xx, 4xx, 5xx)
                    String errorMsg = "API call '" + methodName + "' failed: HTTP " + response.code() + " " + response.message();
                    String errorBodyContent = null;
                    // Try to read the error body for more details
                    if (response.errorBody() != null) {
                        try {
                            errorBodyContent = response.errorBody().string();
                            if (errorBodyContent != null && !errorBodyContent.isEmpty()) {
                                errorMsg += " - Body: " + errorBodyContent;
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error reading error body for " + methodName, e);
                            errorMsg += " (Error reading error body)";
                        }
                    }
                    Log.e(TAG, errorMsg); // Log the detailed error
                    customCallback.onError(errorMsg); // Notify the custom callback of the failure
                }
            }

            @Override
            public void onFailure(Call<T> call, Throwable t) {
                // The request could not be executed due to network issues, timeouts,
                // DNS resolution problems, etc.
                String networkErrorMsg = "Network error during API call '" + methodName + "': " + t.getMessage();
                Log.e(TAG, networkErrorMsg, t); // Log the stack trace for network errors
                customCallback.onError(networkErrorMsg); // Notify the custom callback
            }
        };
    }

    // ----------------------------------------------------------------
    // AUTH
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

    public void registerDevice(String token, DeviceRegistrationRequest request, ApiCallback<Void> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for registerDevice. User: " + request.getUserId() + ", Token: " + request.getToken());
            mockHandler.postDelayed(() -> {
                Log.d(MOCK_TAG, "Mock device registration successful.");
                callback.onSuccess(null);
            }, 400); // Short delay
            return;
        }
        apiService.registerDevice(token, request).enqueue(createRetrofitCallback(callback, "registerDevice"));
    }

    public void unregisterDevice(String token, String userId, ApiCallback<Void> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for unregisterDevice. User: " + userId);
            mockHandler.postDelayed(() -> {
                Log.d(MOCK_TAG, "Mock device unregistration successful.");
                callback.onSuccess(null);
            }, 300); // Short delay
            return;
        }
        apiService.unregisterDevice(token, userId).enqueue(createRetrofitCallback(callback, "unregisterDevice"));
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
                    public void onResponse(Call<AudioDataResponse> call,
                                           Response<AudioDataResponse> response) {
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


    /**
     * New wrapper method for uploading encrypted session data.
     *
     * @param token    The auth token (without the "Bearer " prefix)
     * @param file     The encrypted audio file wrapped in a MultipartBody.Part
     * @param metadata The JSON metadata wrapped in a RequestBody
     * @param callback Callback for success or error response.
     */
    public void uploadSessionData(String token, MultipartBody.Part file, RequestBody metadata,
                                  ApiCallback<SessionSubmissionResponse> callback) {
        if (useMockData) {
            SessionSubmissionResponse mockResponse = new SessionSubmissionResponse();
            callback.onSuccess(mockResponse);
            return;
        }

        apiService.uploadSessionData("Bearer " + token, file, metadata)
                .enqueue(new Callback<SessionSubmissionResponse>() {
            @Override
            public void onResponse(Call<SessionSubmissionResponse> call,
                                   Response<SessionSubmissionResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onError("Upload failed with code: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<SessionSubmissionResponse> call, Throwable t) {
                callback.onError("Upload failed: " + t.getMessage());
            }
        });
    }

    // Method to refresh pending data list (used by Repository)
    public void refreshPendingData(String token, final ApiCallback<List<ProcessedDataEntry>> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for refreshPendingData.");
            // Simulate network delay and call mock generator
            mockHandler.postDelayed(() -> callback.onSuccess(getMockPendingDataList()), 600);
            return;
        }
        apiService.getPendingData(token).enqueue(new Callback<List<ProcessedDataEntry>>() {
            @Override
            public void onResponse(Call<List<ProcessedDataEntry>> call, Response<List<ProcessedDataEntry>> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body()); // Can be null or empty list
                } else {
                    callback.onError("Failed to get pending data: " + response.code() + " " + response.message());
                }
            }
            @Override
            public void onFailure(Call<List<ProcessedDataEntry>> call, Throwable t) {
                callback.onError("Network error (getPendingData): " + t.getMessage());
            }
        });
    }

    // Method to get session transcript JSON (used by Repository)
    public void getSessionTranscript(String token, String dataId, final ApiCallback<String> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for getSessionTranscript (ID: " + dataId + ").");
            // Simulate network delay and call mock generator
            mockHandler.postDelayed(() -> callback.onSuccess(getMockTranscriptJson(dataId)), 800);
            return;
        }
        apiService.getSessionTranscript(token, dataId).enqueue(new Callback<String>() {
            @Override
            public void onResponse(Call<String> call, Response<String> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onError("Failed to get session transcript: " + response.code() + " " + response.message());
                }
            }
            @Override
            public void onFailure(Call<String> call, Throwable t) {
                callback.onError("Network error (getSessionTranscript): " + t.getMessage());
            }
        });
    }

    // Method to submit the final transcript JSON (used by Repository)
    public void submitFinalTranscript(String token, String dataId, String transcriptJson, final ApiCallback<Void> callback) {
        if (useMockData) {
            callback.onSuccess(null); // Mock success
            return;
        }
        apiService.submitFinalTranscript(token, dataId, transcriptJson).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(null);
                } else {
                    callback.onError("Failed to submit final transcript: " + response.code() + " " + response.message());
                }
            }
            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                callback.onError("Network error (submitFinalTranscript): " + t.getMessage());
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

        apiService.searchProfiles("Bearer " + token, query)
                .enqueue(new Callback<List<ProfileResponse>>() {
            @Override
            public void onResponse(Call<List<ProfileResponse>> call,
                                   Response<List<ProfileResponse>> response) {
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
        response.setDateOfBirth("1990-01-01");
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

    private List<ProcessedDataEntry> getMockPendingDataList() {
        List<ProcessedDataEntry> mockList = new ArrayList<>();

        ProcessedDataEntry entry1 = new ProcessedDataEntry();
        entry1.setId("mock_transcript_id_001");
        entry1.setTitle("Review: Session P. Adams - 2024-03-15");
        entry1.setDescription("Ready for final review.");
        entry1.setProcessedAt(new Date(System.currentTimeMillis() - 86400000)); // ~1 day ago
        mockList.add(entry1);

        ProcessedDataEntry entry2 = new ProcessedDataEntry();
        entry2.setId("mock_transcript_id_002");
        entry2.setTitle("Review: Session C. Barker - 2024-03-14");
        entry2.setDescription("Please review generated transcript.");
        entry2.setProcessedAt(new Date(System.currentTimeMillis() - 172800000)); // ~2 days ago
        mockList.add(entry2);

        ProcessedDataEntry entry3 = new ProcessedDataEntry();
        entry3.setId("mock_transcript_id_003");
        entry3.setTitle("Review: Session D. Edwards - 2024-03-12");
        entry3.setDescription("Needs attention.");
        entry3.setProcessedAt(new Date(System.currentTimeMillis() - 345600000)); // ~4 days ago
        mockList.add(entry3);

        Log.d(MOCK_TAG, "Generated " + mockList.size() + " mock pending items.");
        return mockList;
    }

    /**
     * Generates a mock transcript JSON string based on the dataId.
     */
    private String getMockTranscriptJson(String dataId) {
        String mockJson;
        switch (dataId) {
            case "mock_transcript_id_001":
                mockJson = "[{\"speaker\":\"Patient\",\"text\":\"I've been struggling with the project deadline.\"},"
                        + "{\"speaker\":\"Therapist\",\"text\":\"Okay, let's unpack that. What specifically feels overwhelming?\"},"
                        + "{\"speaker\":\"Patient\",\"text\":\"Just the sheer volume of work and the lack of clear direction.\"},"
                        + "{\"speaker\":\"Therapist\",\"text\":\"That sounds stressful. Have you tried breaking it down into smaller steps?\"},"
                        + "{\"speaker\":\"Patient\",\"text\":\"Not yet, I didn't know where to start.\"}]";
                break;
            case "mock_transcript_id_002":
                mockJson = "[{\"speaker\":\"Therapist\",\"text\":\"Last time we talked about setting boundaries. How did that go?\"},"
                        + "{\"speaker\":\"Patient\",\"text\":\"It was hard. I managed to say no once, but felt guilty.\"},"
                        + "{\"speaker\":\"Therapist\",\"text\":\"That's a significant first step! Acknowledge that success. The guilt is normal initially.\"},"
                        + "{\"speaker\":\"Patient\",\"text\":\"Okay, I guess so.\"}]";
                break;
            case "mock_transcript_id_003":
                mockJson = "[{\"speaker\":\"Patient\",\"text\":\"Feeling a bit better this week.\"},"
                        + "{\"speaker\":\"Therapist\",\"text\":\"That's good to hear. What contributed to that?\"}]";
                break;
            default:
                Log.w(MOCK_TAG, "getMockTranscriptJson called with unknown mock ID: " + dataId);
                mockJson = "[]"; // Return empty JSON array
                break;
        }
        Log.d(MOCK_TAG, "Generated mock transcript JSON for ID: " + dataId);
        return mockJson;
    }
}

