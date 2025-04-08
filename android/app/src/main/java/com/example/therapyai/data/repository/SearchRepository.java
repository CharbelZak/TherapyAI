package com.example.therapyai.data.repository;

import android.util.Log;

// Import NEW local models
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.SessionDetail;
import com.example.therapyai.data.local.models.SessionSummary;
import com.example.therapyai.data.local.models.SentimentScore;
import com.example.therapyai.data.local.models.TimedNote;
import com.example.therapyai.data.local.models.TranscriptEntry;
// Import NEW remote response models
import com.example.therapyai.data.remote.models.SessionDetailResponse;
import com.example.therapyai.data.remote.models.SessionSummaryResponse;
import com.example.therapyai.data.remote.models.ProfileResponse;
// Import API implementation
import com.example.therapyai.data.remote.TherapyApiImpl;


import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors; // Using streams for cleaner conversion

public class SearchRepository {

    private static final String TAG = "SearchRepository";
    private static SearchRepository instance;
    private final TherapyApiImpl apiImpl;

    private SearchRepository(TherapyApiImpl apiImpl) {
        this.apiImpl = apiImpl;
    }

    // Initialization remains the same
    public static synchronized void init(boolean useMockData) {
        if (instance == null) {
            instance = new SearchRepository(TherapyApiImpl.getInstance(useMockData));
        }
    }

    public static synchronized SearchRepository getInstance() {
        if (instance == null) {
            // Consider using dependency injection framework in a real app
            // For now, ensure init() is called in Application class or similar entry point
            Log.w(TAG, "SearchRepository accessed before init(). Initializing with useMockData=false.");
            init(false); // Default to false if not initialized, but this is risky
            // throw new IllegalStateException("SearchRepository not initialized! Call init() first.");
        }
        return instance;
    }

    // --- Callback Interfaces ---

    // Callback for profile search results
    public interface ProfileSearchCallback {
        void onProfilesFound(List<Profile> profiles);
        void onError(String error);
    }

    // Callback for session summary search results
    public interface SessionSearchCallback {
        void onSessionsFound(List<SessionSummary> sessionSummaries);
        void onError(String error);
    }

    // Callback for fetching full session details
    public interface SessionDetailCallback {
        void onSessionDetailFound(SessionDetail sessionDetail);
        void onError(String error);
    }


    // --- Public Methods ---

    public void performProfileSearch(String query, ProfileSearchCallback callback) {
        apiImpl.searchProfiles(query, new TherapyApiImpl.ApiCallback<List<ProfileResponse>>() {
            @Override
            public void onSuccess(List<ProfileResponse> result) {
                if (result == null) {
                    Log.w(TAG, "Profile search returned null list.");
                    callback.onProfilesFound(new ArrayList<>()); // Return empty list
                    return;
                }
                List<Profile> profiles = convertToProfiles(result);
                Log.d(TAG, "Profile search success. Found " + profiles.size() + " profiles.");
                callback.onProfilesFound(profiles);
            }

            @Override
            public void onError(String errorMsg) {
                Log.e(TAG, "Profile search failed: " + errorMsg);
                callback.onError(errorMsg);
            }
        });
    }

    // Updated: Perform search for session summaries
    public void performSessionSearch(String query, SessionSearchCallback callback) {
        apiImpl.searchSessions(query, new TherapyApiImpl.ApiCallback<List<SessionSummaryResponse>>() {
            @Override
            public void onSuccess(List<SessionSummaryResponse> result) {
                if (result == null) {
                    Log.w(TAG, "Session search returned null list.");
                    callback.onSessionsFound(new ArrayList<>()); // Return empty list
                    return;
                }
                List<SessionSummary> summaries = convertToSessionSummaries(result);
                Log.d(TAG, "Session search success. Found " + summaries.size() + " summaries.");
                callback.onSessionsFound(summaries);
            }

            @Override
            public void onError(String errorMsg) {
                Log.e(TAG, "Session search failed: " + errorMsg);
                callback.onError(errorMsg);
            }
        });
    }

    // NEW: Fetch full details for a specific session
    public void getSessionDetails(String sessionId, SessionDetailCallback callback) {
        apiImpl.getSessionDetails(sessionId, new TherapyApiImpl.ApiCallback<SessionDetailResponse>() {
            @Override
            public void onSuccess(SessionDetailResponse result) {
                if (result == null) {
                    Log.e(TAG, "getSessionDetails returned null for ID: " + sessionId);
                    callback.onError("Failed to retrieve session details (null response).");
                    return;
                }
                try {
                    SessionDetail detail = convertToSessionDetail(result);
                    Log.d(TAG, "Session detail fetch success for ID: " + sessionId);
                    callback.onSessionDetailFound(detail);
                } catch (Exception e) {
                    // Catch potential errors during conversion (e.g., null fields in response)
                    Log.e(TAG, "Error converting SessionDetailResponse to SessionDetail for ID: " + sessionId, e);
                    callback.onError("Failed to process session details: " + e.getMessage());
                }
            }

            @Override
            public void onError(String errorMsg) {
                Log.e(TAG, "Session detail fetch failed for ID " + sessionId + ": " + errorMsg);
                callback.onError(errorMsg);
            }
        });
    }


    // --- Conversion Helper Methods ---

    private List<Profile> convertToProfiles(List<ProfileResponse> responses) {
        if (responses == null) return new ArrayList<>();
        // Using Java 8 streams for concise conversion
        return responses.stream()
                .map(response -> new Profile(
                        response.getId(),
                        response.getName(),
                        response.getAge(),
                        response.getNationalId(),
                        response.getPictureUrl(),
                        // Ensure dataEntryIds list is not null
                        response.getDataEntryIds() != null ? new ArrayList<>(response.getDataEntryIds()) : new ArrayList<>()
                ))
                .collect(Collectors.toList());
    }

    private List<SessionSummary> convertToSessionSummaries(List<SessionSummaryResponse> responses) {
        if (responses == null) return new ArrayList<>();
        return responses.stream()
                .map(response -> new SessionSummary(
                        response.getId(),
                        response.getPatientId(),
                        response.getPatientName(),
                        response.getTherapistId(),
                        response.getTherapistName(),
                        response.getTitle(),
                        response.getDate(),
                        response.getDescriptionPreview()
                ))
                .collect(Collectors.toList());
    }

    private SessionDetail convertToSessionDetail(SessionDetailResponse response) {
        if (response == null) {
            throw new IllegalArgumentException("Cannot convert null SessionDetailResponse");
        }

        // Convert Notes
        List<String> generalNotes = new ArrayList<>();
        List<TimedNote> timedNotes = new ArrayList<>();
        String summary = "";
        if (response.getNotes() != null) {
            if (response.getNotes().getRegular_notes() != null) {
                generalNotes.addAll(response.getNotes().getRegular_notes());
            }
            if (response.getNotes().getTimed_notes() != null) {
                timedNotes = response.getNotes().getTimed_notes().stream()
                        .map(tn -> new TimedNote(tn.getTime(), tn.getNote()))
                        .collect(Collectors.toList());
            }
            summary = response.getNotes().getSummary() != null ? response.getNotes().getSummary() : "";
        }

        // Convert Transcript/Sentiment Entries
        List<TranscriptEntry> transcriptEntries = new ArrayList<>();
        if (response.getSentiment_scores() != null) {
            transcriptEntries = response.getSentiment_scores().stream()
                    .map(se -> new TranscriptEntry(
                            se.getTherapist_sentence(),
                            se.getTherapist_sentence_time(),
                            se.getPatient_sentence(),
                            se.getPatient_sentence_time(),
                            new SentimentScore(
                                    (float) se.getPositive(), // Cast from double
                                    (float) se.getNeutral(),
                                    (float) se.getNegative()
                            )
                    ))
                    .collect(Collectors.toList());
        }

        // Create the final SessionDetail object
        return new SessionDetail(
                response.getId(),
                null, // therapistId is not in the response JSON provided! API needs update or assume from name/email?
                response.getTherapist_name(),
                response.getTherapist_email(),
                response.getPatient_id(),
                response.getPatient_name(),
                response.getPatient_email(),
                response.getTreatment_date(),
                generalNotes,
                timedNotes,
                summary,
                transcriptEntries
        );
    }
}