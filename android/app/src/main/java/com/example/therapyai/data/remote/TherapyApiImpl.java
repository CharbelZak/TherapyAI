package com.example.therapyai.data.remote;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.SessionManager;
// Import NEW response/request models
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.remote.models.SessionDetailResponse;
import com.example.therapyai.data.remote.models.SessionSummaryResponse;
// Import necessary existing models
import com.example.therapyai.data.remote.models.DeviceRegistrationRequest;
import com.example.therapyai.data.remote.models.LoginRequest;
import com.example.therapyai.data.remote.models.LoginResponse;
import com.example.therapyai.data.remote.models.PasswordChangeRequest;
import com.example.therapyai.data.remote.models.PasswordResetResponse;
import com.example.therapyai.data.remote.models.ProcessedDataEntry;
import com.example.therapyai.data.remote.models.ProfileResponse;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.google.gson.Gson; // Keep if used for metadata/mocking

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date; // Keep if used for mocking
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class TherapyApiImpl {

    private static final String TAG = "TherapyApiImpl";
    private static final String MOCK_TAG = "TherapyApiImpl_Mock";
    private static TherapyApiImpl instance;
    private final TherapyApiService apiService;
    private final boolean useMockData;
    private final Handler mockHandler = new Handler(Looper.getMainLooper());
    private final Gson gson = new Gson();

    private TherapyApiImpl(TherapyApiService apiService, boolean useMockData) {
        this.apiService = apiService;
        this.useMockData = useMockData;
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

    private <T> Callback<T> createRetrofitCallback(final ApiCallback<T> customCallback, final String methodName) {
        return new Callback<T>() {
            @Override
            public void onResponse(Call<T> call, Response<T> response) {
                if (response.isSuccessful() && response.body() != null) {
                    customCallback.onSuccess(response.body());
                } else if (response.isSuccessful() && response.body() == null && response.code() >= 200 && response.code() < 300) {
                    // Handle successful responses with no body (e.g., 204 No Content for Void calls)
                    // Need to cast null carefully based on expected <T> type if it's Void.
                    if (customCallback != null) {
                        try {
                            // It works for ApiCallback<Void>.
                            // If T is something else, this might crash, but shouldn't happen for 2xx + null body unless API spec is weird.
                            customCallback.onSuccess(null);
                        } catch (ClassCastException e) {
                            Log.e(TAG, "Callback type mismatch for null body success response in " + methodName, e);
                            customCallback.onError("Unexpected null body for successful response: " + response.code());
                        }
                    }
                }
                else if (response.code() == 401) {
                    // Attempted refresh likely failed or wasn't applicable
                    SessionManager.getInstance().forceLogout();
                    customCallback.onError("Authentication error ("+ response.code() +"). Please log in again.");
                }
                else {
                    String errorMsg = "API call '" + methodName + "' failed: HTTP " + response.code() + " " + response.message();
                    String errorBodyContent = "";
                    if (response.errorBody() != null) {
                        try {
                            errorBodyContent = response.errorBody().string();
                            if (!errorBodyContent.isEmpty()) {
                                errorMsg += " - Body: " + errorBodyContent;
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error reading error body for " + methodName, e);
                        }
                    }
                    Log.e(TAG, errorMsg);
                    customCallback.onError(errorMsg);
                }
            }

            @Override
            public void onFailure(Call<T> call, Throwable t) {
                String networkErrorMsg = "Network error during API call '" + methodName + "': " + t.getMessage();
                Log.e(TAG, networkErrorMsg, t);
                customCallback.onError(networkErrorMsg);
            }
        };
    }



    public void loginUser(String username, String password, ApiCallback<LoginResponse> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for loginUser.");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockLoginResponse(username)), 300);
            return;
        }
        LoginRequest request = new LoginRequest(username, password);
        apiService.login(request).enqueue(createRetrofitCallback(callback, "loginUser"));
    }

    public void forgotPassword(String email, ApiCallback<PasswordResetResponse> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for forgotPassword.");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockPasswordResetResponse()), 300);
            return;
        }
        apiService.forgotPassword(email).enqueue(createRetrofitCallback(callback, "forgotPassword"));
    }

    public void changePassword(String token, String secToken, String newPassword, ApiCallback<PasswordResetResponse> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for changePassword.");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockPasswordResetResponse()), 300);
            return;
        }
        PasswordChangeRequest request = new PasswordChangeRequest();
        request.setTokenSec(secToken);
        request.setNewPassword(newPassword);
        apiService.changePassword("Bearer " + token, request)
                .enqueue(createRetrofitCallback(callback, "changePassword"));
    }

    public void registerDevice(String token, DeviceRegistrationRequest request, ApiCallback<Void> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for registerDevice. User: " + request.getUserId());
            mockHandler.postDelayed(() -> {
                Log.d(MOCK_TAG, "Mock device registration successful.");
                callback.onSuccess(null);
            }, 400);
            return;
        }
        apiService.registerDevice("Bearer " + token, request).enqueue(createRetrofitCallback(callback, "registerDevice"));
    }

    public void unregisterDevice(String token, String userId, ApiCallback<Void> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for unregisterDevice. User: " + userId);
            mockHandler.postDelayed(() -> {
                Log.d(MOCK_TAG, "Mock device unregistration successful.");
                callback.onSuccess(null);
            }, 300);
            return;
        }
        apiService.unregisterDevice("Bearer " + token, userId).enqueue(createRetrofitCallback(callback, "unregisterDevice"));
    }

    // --- Search Methods ---

    public void searchProfiles(String query, ApiCallback<List<ProfileResponse>> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for searchProfiles.");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockProfiles(query)), 500);
            return;
        }
        String token = EphemeralPrefs.getInstance().getSessionToken(); // Check if still valid approach
        if (token == null || token.isEmpty()) {
            callback.onError("Authentication token not found. Please log in.");
            return;
        }
        apiService.searchProfiles("Bearer " + token, query)
                .enqueue(createRetrofitCallback(callback, "searchProfiles"));
    }

    public void searchSessions(String query, ApiCallback<List<SessionSummaryResponse>> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for searchSessions.");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockSessionSummaries(query)), 600);
            return;
        }
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null || token.isEmpty()) {
            callback.onError("Authentication token not found. Please log in.");
            return;
        }
        // Call the updated API endpoint
        apiService.searchSessions("Bearer " + token, query)
                .enqueue(createRetrofitCallback(callback, "searchSessions"));
    }

    public void getOwnProfile(ApiCallback<ProfileResponse> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for getOwnProfile.");
            // Simulate fetching profile based on logged-in user (use a fixed mock ID for simulation)
            String mockPatientId = "patient_mockUser123"; // Example mock ID
            mockHandler.postDelayed(() -> callback.onSuccess(getMockOwnProfile(mockPatientId)), 350);
            return;
        }
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null || token.isEmpty()) {
            callback.onError("Authentication token not found. Please log in.");
            return;
        }
        apiService.getOwnProfile("Bearer " + token)
                .enqueue(createRetrofitCallback(callback, "getOwnProfile"));
    }

    public void getOwnSessions(ApiCallback<List<SessionSummaryResponse>> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for getOwnSessions.");
            // Simulate fetching sessions based on logged-in user
            String mockPatientId = "patient_mockUser123"; // Use the same mock ID
            mockHandler.postDelayed(() -> callback.onSuccess(getMockOwnSessions(mockPatientId)), 550);
            return;
        }
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null || token.isEmpty()) {
            callback.onError("Authentication token not found. Please log in.");
            return;
        }
        apiService.getOwnSessions("Bearer " + token)
                .enqueue(createRetrofitCallback(callback, "getOwnSessions"));
    }

    // --- Session Detail Method ---

    public void getSessionDetails(String sessionId, ApiCallback<SessionDetailResponse> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for getSessionDetails (ID: " + sessionId + ").");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockSessionDetail(sessionId)), 700);
            return;
        }
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null || token.isEmpty()) {
            callback.onError("Authentication token not found. Please log in.");
            return;
        }
        apiService.getSessionDetails("Bearer " + token, sessionId)
                .enqueue(createRetrofitCallback(callback, "getSessionDetails"));
    }


    public void uploadSessionData(String token, MultipartBody.Part file, RequestBody metadata, ApiCallback<SessionSubmissionResponse> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for uploadSessionData.");
            mockHandler.postDelayed(() -> {
                SessionSubmissionResponse mockResponse = new SessionSubmissionResponse();
                // Populate mockResponse if needed
                callback.onSuccess(mockResponse);
            }, 800);
            return;
        }
        apiService.uploadSessionData("Bearer " + token, file, metadata)
                .enqueue(createRetrofitCallback(callback, "uploadSessionData"));
    }

    public void refreshPendingData(String token, final ApiCallback<List<ProcessedDataEntry>> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for refreshPendingData.");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockPendingDataList()), 600);
            return;
        }
        apiService.getPendingData("Bearer " + token).enqueue(createRetrofitCallback(callback, "refreshPendingData"));
    }

    public void getSessionTranscriptForEditing(String token, String dataId, final ApiCallback<String> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for getSessionTranscriptForEditing (ID: " + dataId + ").");
            mockHandler.postDelayed(() -> callback.onSuccess(getMockTranscriptJsonForEditing(dataId)), 800);
            return;
        }
        apiService.getSessionTranscriptForEditing("Bearer " + token, dataId).enqueue(createRetrofitCallback(callback, "getSessionTranscriptForEditing"));
    }

    public void submitFinalTranscript(String token, String dataId, String transcriptJson, final ApiCallback<Void> callback) {
        if (useMockData) {
            Log.d(MOCK_TAG, "Using mock data for submitFinalTranscript (ID: " + dataId + ").");
            mockHandler.postDelayed(() -> callback.onSuccess(null), 400);
            return;
        }
        apiService.submitFinalTranscript("Bearer " + token, dataId, transcriptJson).enqueue(createRetrofitCallback(callback, "submitFinalTranscript"));
    }


    // ================================================================
    // MOCK DATA UTILS - **UPDATE THESE THOROUGHLY**
    // ================================================================

    private LoginResponse getMockLoginResponse(String username) {
        // Keep this structure, adjust roles if needed
        LoginResponse response = new LoginResponse();
        response.setToken("mock_token_" + UUID.randomUUID().toString());
        response.setRefreshToken("mock_refresh_" + UUID.randomUUID().toString());
        response.setUserId(username.startsWith("pa") ? "patient_" + username : "therapist_" + username);
        response.setUserName("John");
        response.setUserLastName("Doe");
        response.setDateOfBirth("1990-01-01"); // Example
        response.setUserType(username.startsWith("pa") ? "PATIENT" : "THERAPIST");
        return response;
    }

    private PasswordResetResponse getMockPasswordResetResponse() {
        PasswordResetResponse response = new PasswordResetResponse();
        response.setSuccess(true);
        response.setMessage("Operation completed successfully (mock)");
        return response;
    }

    private List<ProfileResponse> getMockProfiles(String query) {
        List<ProfileResponse> mockProfiles = new ArrayList<>();
        int count = query.isEmpty() ? 5 : 2; // Fewer results if query exists
        for (int i = 1; i <= count; i++) {
            ProfileResponse profile = new ProfileResponse();
            String patientId = "mock_P_" + (100 + i);
            profile.setId(patientId);
            profile.setFullName("Patient " + query + " " + i);
            profile.setPictureUrl("https://i.pravatar.cc/150?img=" + i); // Placeholder image service
            profile.setDateOfBirth(getRandomDate(2000, 365 * 2));
            // Give some mock session IDs associated with this profile
//            List<String> sessionIds = new ArrayList<>();
//            sessionIds.add("mock_S_" + patientId + "_1");
//            sessionIds.add("mock_S_" + patientId + "_2");
//            profile.setDataEntryIds(sessionIds);
            mockProfiles.add(profile);

            // Add mock session scores
            List<ProfileResponse.SessionScores> scores = new ArrayList<>();
            int sessionCount = 3 + (int)(Math.random() * 5); // Random number of sessions (3-7)
            List<String> sessionIds = new ArrayList<>(); // Also keep track of IDs if needed

            for (int j = 1; j <= sessionCount; j++) {
                String sessionId = "mock_S_" + patientId + "_" + j;
                String title = "Mock Session " + j;
                sessionIds.add(sessionId);

                String date = getRandomDate(2023, 365 * 2); // Sessions within last 2 years
                String desc = "Mock session " + j + " summary excerpt for " + profile.getFullName() + ".";
                // Generate random scores (summing roughly to 1)
//                double neg = Math.random() * 0.5;
//                double pos = Math.random() * (1.0 - neg);
//                double neu = 1.0 - neg - pos;
                double neg = Math.random() * 0.4; // More likely neutral/positive
                double pos = Math.random() * 0.6;
                if (i == 1 || i == 2) neg = Math.random() * 0.6; // More negative early on
                if (i >= 4) pos = 0.4 + Math.random() * 0.6; // More positive later

                double neu = 1.0 - neg - pos;
                if (neu < 0) { // Basic normalization if sum > 1
                    double total = neg+pos;
                    neg = neg/total;
                    pos = pos/total;
                    neu = 0;
                }


                scores.add(new ProfileResponse.SessionScores(sessionId, title, date, desc.substring(0, Math.min(desc.length(), 50)), pos, neu, neg));
            }

            // Set the generated scores and IDs on the profile response
            profile.setSessionScores(scores);
//            profile.setDataEntryIds(sessionIds); // Keep setting this if ProfileResponse requires it

            mockProfiles.add(profile);
        }
        Log.d(MOCK_TAG, "Generated " + mockProfiles.size() + " mock profiles for query: " + query);
        // Log details of the first mock profile's scores for debugging
        if (!mockProfiles.isEmpty() && mockProfiles.get(0).getSessionScores() != null && !mockProfiles.get(0).getSessionScores().isEmpty()) {
            Log.d(MOCK_TAG, "First mock profile (" + mockProfiles.get(0).getFullName() + ") has " + mockProfiles.get(0).getSessionScores().size() + " session scores.");
            // Log first score details
            ProfileResponse.SessionScores firstScore = mockProfiles.get(0).getSessionScores().get(0);
            Log.d(MOCK_TAG, " -> First Score Example: ID=" + firstScore.getSessionId() + ", Date=" + firstScore.getDate() + ", Desc=" + firstScore.getShortDescription() + ", P=" + firstScore.getPositive());
        } else if (!mockProfiles.isEmpty()){
            Log.d(MOCK_TAG, "First mock profile (" + mockProfiles.get(0).getFullName() + ") has NO session scores.");
        }

        Log.d(MOCK_TAG, "Generated " + mockProfiles.size() + " mock profiles for query: " + query);
        return mockProfiles;

    }

    private ProfileResponse getMockOwnProfile(String patientId) {
        ProfileResponse profile = new ProfileResponse();
        profile.setId(patientId); // Use the provided ID
        profile.setFullName("Mock Patient User"); // Example name
        profile.setEmail(patientId + "@mockdomain.com");
        profile.setPictureUrl("https://i.pravatar.cc/150?img=5"); // Example image
        profile.setDateOfBirth("1995-05-15");
        // Add mock session scores if your ProfileResponse includes them directly
        // For simplicity here, we assume scores are primarily viewed in the profile *detail* screen,
        // but you could add summarized scores if needed.
        List<ProfileResponse.SessionScores> scores = new ArrayList<>();
        // Add some dummy scores if needed by the structure
        scores.add(new ProfileResponse.SessionScores("mock_S_"+patientId+"_1", "Session 1", "2024-01-10", "Brief note 1", 0.6, 0.3, 0.1));
        scores.add(new ProfileResponse.SessionScores("mock_S_"+patientId+"_2", "Session 2", "2024-01-17", "Brief note 2", 0.7, 0.2, 0.1));
        profile.setSessionScores(scores); // Assuming ProfileResponse needs this

        Log.d(MOCK_TAG, "Generated mock own profile for ID: " + patientId);
        return profile;
    }

    private List<SessionSummaryResponse> getMockOwnSessions(String patientId) {
        List<SessionSummaryResponse> mockSessions = new ArrayList<>();
        int count = 5; // Give the mock patient 5 sessions
        for (int i = 1; i <= count; i++) {
            SessionSummaryResponse entry = new SessionSummaryResponse();
            String sessionId = "mock_S_" + patientId + "_" + i;
            entry.setId(sessionId);
            entry.setPatientId(patientId); // Correct patient ID
            entry.setPatientName("Mock Patient User"); // Consistent name
            entry.setTherapistId("mock_T_DrSmith");
            entry.setTherapistName("Dr. Smith");
            entry.setTitle("My Session #" + i);
            entry.setDate("2024-03-" + (20 + i)); // Example dates
            entry.setDescriptionPreview("Focus on technique " + i + ", discussed weekly progress...");
            mockSessions.add(entry);
        }
        Log.d(MOCK_TAG, "Generated " + mockSessions.size() + " mock own sessions for patient ID: " + patientId);
        return mockSessions;
    }

    private List<SessionSummaryResponse> getMockSessionSummaries(String query) {
        List<SessionSummaryResponse> mockEntries = new ArrayList<>();
        int count = query.isEmpty() ? 8 : 3;
        for (int i = 1; i <= count; i++) {
            SessionSummaryResponse entry = new SessionSummaryResponse();
            String patientId = "mock_P_" + (100 + (i % 3));
            String sessionId = "mock_S_" + patientId + "_" + i;
            entry.setId(sessionId);
            entry.setPatientId(patientId);
            entry.setPatientName("Patient " + (100 + (i % 3)));
            entry.setTherapistId("mock_T_DrSmith");
            entry.setTherapistName("Dr. Smith");
            entry.setTitle("Session " + query + " #" + i + " with Patient " + (100 + (i % 3)));
            entry.setDate("2024-04-" + (10 + i));
            entry.setDescriptionPreview("Discussed progress on goals, explored coping mechanisms related to " + query + "...");
            mockEntries.add(entry);
        }
        Log.d(MOCK_TAG, "Generated " + mockEntries.size() + " mock session summaries for query: " + query);
        return mockEntries;
    }

    private SessionDetailResponse getMockSessionDetail(String sessionId) {
        SessionDetailResponse detail = new SessionDetailResponse();
        detail.setId(sessionId);
        String patientId = "mock_P_Unknown";
        String[] parts = sessionId.split("_");
        if (parts.length >= 4 && parts[2].equals("P")) {
            patientId = parts[1] + "_" + parts[2] + "_" + parts[3];
        }

        detail.setPatient_id(patientId);
        detail.setPatient_name("Mock Patient " + patientId.substring(patientId.length()-3)); // Extract number
        detail.setPatient_email(patientId + "@mock.com");
        detail.setTherapist_name("Dr. Mock Therapist");
        detail.setTherapist_email("dr.mock@therapy.ai");
        detail.setTreatment_date("2024-03-" + (10 + (sessionId.hashCode() % 15)));

        // Notes
        SessionDetailResponse.Notes notes = new SessionDetailResponse.Notes();
        List<String> generalNotes = new ArrayList<>();
        generalNotes.add("Session started on time.");
        generalNotes.add("Patient reported feeling anxious about upcoming presentation.");
        generalNotes.add("Explored cognitive distortions related to the anxiety.");
        notes.setRegular_notes(generalNotes);

        List<SessionDetailResponse.TimedNoteEntry> timedNotes = new ArrayList<>();
        SessionDetailResponse.TimedNoteEntry tne1 = new SessionDetailResponse.TimedNoteEntry();
        tne1.setTime("00:05:30"); // 5 min 30 sec
        tne1.setNote("Patient described physical symptoms of anxiety (racing heart).");
        timedNotes.add(tne1);
        SessionDetailResponse.TimedNoteEntry tne2 = new SessionDetailResponse.TimedNoteEntry();
        tne2.setTime("00:15:10");
        tne2.setNote("Identified 'catastrophizing' thought pattern.");
        timedNotes.add(tne2);
        SessionDetailResponse.TimedNoteEntry tne3 = new SessionDetailResponse.TimedNoteEntry();
        tne3.setTime("00:35:00");
        tne3.setNote("Discussed thought challenging techniques. Patient seemed responsive.");
        timedNotes.add(tne3);
        notes.setTimed_notes(timedNotes);

        notes.setSummary("Productive session focusing on anxiety management for the presentation. Patient engaged well with identifying and challenging negative thoughts. Plan: Practice techniques discussed.");
        detail.setNotes(notes);

        // Transcript / Sentiment Scores
        List<SessionDetailResponse.SentimentScoreEntry> transcript = new ArrayList<>();
        String[] therapistLines = {"Good morning. How have you been feeling since our last session?", "Okay, tell me more about that anxiety.", "That sounds challenging. What thoughts go through your mind?", "I hear that. It sounds like a pattern of catastrophizing.", "Let's try a technique to challenge that thought. What's the evidence against it?", "That's a good start. What's a more balanced thought?", "Good morning. How have you been feeling since our last session?", "Okay, tell me more about that anxiety.", "That sounds challenging. What thoughts go through your mind?", "I hear that. It sounds like a pattern of catastrophizing.", "Let's try a technique to challenge that thought. What's the evidence against it?", "That's a good start. What's a more balanced thought?"};
        String[] patientLines = {"Okay, I guess. A bit anxious about the presentation next week.", "It's just... overwhelming. I keep thinking I'll mess up completely.", "Like, 'Everyone will think I'm incompetent', 'I'll forget everything'.", "Yeah... I guess I do jump to the worst conclusion.", "Well... I have prepared a lot. And I've given okay presentations before.", "Maybe... 'It's normal to be nervous, but I'm prepared and can handle it.'", "Okay, I guess. A bit anxious about the presentation next week.", "It's just... overwhelming. I keep thinking I'll mess up completely.", "Like, 'Everyone will think I'm incompetent', 'I'll forget everything'.", "Yeah... I guess I do jump to the worst conclusion.", "Well... I have prepared a lot. And I've given okay presentations before.", "Maybe... 'It's normal to be nervous, but I'm prepared and can handle it.'" };
        float baseTime = 0;
        for (int i = 0; i < Math.min(therapistLines.length, patientLines.length); i++) {
            SessionDetailResponse.SentimentScoreEntry entry = new SessionDetailResponse.SentimentScoreEntry();
            entry.setTherapist_sentence(therapistLines[i]);
            entry.setTherapist_sentence_time(String.format("%.1f", baseTime)); // Time in seconds
            baseTime += 5.0 + Math.random() * 15.0; // Add 5-20 sec
            entry.setPatient_sentence(patientLines[i]);
            entry.setPatient_sentence_time(String.format("%.1f", baseTime));
            baseTime += 10.0 + Math.random() * 40.0; // Add 10-50 sec

            // Assign mock sentiments (make them vary a bit)
            double neg = Math.random() * 0.4; // More likely neutral/positive
            double pos = Math.random() * 0.6;
            if (i == 1 || i == 2) neg = Math.random() * 0.6; // More negative early on
            if (i >= 4) pos = 0.4 + Math.random() * 0.6; // More positive later

            double neu = 1.0 - neg - pos;
            if (neu < 0) { // Basic normalization if sum > 1
                double total = neg+pos;
                neg = neg/total;
                pos = pos/total;
                neu = 0;
            }

            entry.setNegative(neg);
            entry.setNeutral(neu);
            entry.setPositive(pos);
            transcript.add(entry);
        }
        detail.setSentiment_scores(transcript);

        Log.d(MOCK_TAG, "Generated mock session detail for ID: " + sessionId);
        return detail;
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

    private String getMockTranscriptJsonForEditing(String dataId) {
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

    private String getRandomDate(int yearStart, int daysAgoMax) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.YEAR, yearStart + (int)(Math.random() * (java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - yearStart + 1)));
        cal.set(java.util.Calendar.DAY_OF_YEAR, 1 + (int)(Math.random() * cal.getActualMaximum(java.util.Calendar.DAY_OF_YEAR)));
        // Or make dates sequential going back
        // cal.add(Calendar.DAY_OF_YEAR, - (int)(Math.random() * daysAgoMax));
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        return sdf.format(cal.getTime());
    }

}