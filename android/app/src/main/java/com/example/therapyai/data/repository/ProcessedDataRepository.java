package com.example.therapyai.data.repository;

import android.util.Log;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.remote.TherapyApiImpl;
import com.example.therapyai.data.remote.models.ProcessedDataEntry; // Keep for Inbox list display
import java.util.List;

public class ProcessedDataRepository {

    private static final String TAG = "ProcessedDataRepository";
    private static ProcessedDataRepository instance;
    private final TherapyApiImpl apiImpl;
    private final MutableLiveData<List<ProcessedDataEntry>> pendingDataLiveData = new MutableLiveData<>();
    private final MutableLiveData<Integer> pendingCountLiveData = new MutableLiveData<>(0);

    private ProcessedDataRepository(TherapyApiImpl apiImpl) {
        this.apiImpl = apiImpl;
    }

    public static synchronized void init(boolean useMockData) {
        if (instance == null) {
            instance = new ProcessedDataRepository(TherapyApiImpl.getInstance(useMockData));
        }
    }

    public static synchronized ProcessedDataRepository getInstance() {
        if (instance == null) {
            throw new IllegalStateException("ProcessedDataRepository not initialized!");
        }
        return instance;
    }

    // Gets the list of pending items for the Inbox
    public LiveData<List<ProcessedDataEntry>> getPendingData() {
        refreshPendingData(); // Trigger refresh when observed
        return pendingDataLiveData;
    }

    public LiveData<Integer> getPendingCount() {
        // Ensure count is updated when pending data is refreshed
        pendingDataLiveData.observeForever(list -> pendingCountLiveData.postValue(list != null ? list.size() : 0));
        return pendingCountLiveData;
    }

    // Refreshes the list of pending items from the server
    public void refreshPendingData() {
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            Log.d(TAG, "No token available, user might be logged out");
            pendingDataLiveData.postValue(null);
            // pendingCountLiveData is updated via observer
            return;
        }

        apiImpl.refreshPendingData("Bearer " + token, new TherapyApiImpl.ApiCallback<List<ProcessedDataEntry>>() {
            @Override
            public void onSuccess(List<ProcessedDataEntry> result) {
                pendingDataLiveData.postValue(result);
                // pendingCountLiveData is updated via observer
                Log.d(TAG, "Pending data updated: " + (result != null ? result.size() : 0) + " items");
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Failed to get pending data: " + error);
                pendingDataLiveData.postValue(null);
                // pendingCountLiveData is updated via observer
            }
        });
    }

    // Gets the full transcript JSON for a specific item
    public void getSessionTranscript(String dataId, final TranscriptCallback callback) {
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            callback.onError("No token available");
            return;
        }

        apiImpl.getSessionTranscriptForEditing("Bearer " + token, dataId, new TherapyApiImpl.ApiCallback<String>() {
            @Override
            public void onSuccess(String transcriptJson) {
                callback.onTranscriptLoaded(transcriptJson);
            }

            @Override
            public void onError(String error) {
                callback.onError("Failed to load transcript: " + error);
            }
        });
    }

    // Submits the final edited transcript JSON back to the server
    public void submitFinalTranscript(String dataId, String transcriptJson, final OperationCallback callback) {
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            callback.onError("No token available");
            return;
        }

        apiImpl.submitFinalTranscript("Bearer " + token, dataId, transcriptJson, new TherapyApiImpl.ApiCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                // IMPORTANT: Refresh the pending list after successful submission
                // so the inbox updates when the user goes back.
                refreshPendingData();
                callback.onSuccess();
            }

            @Override
            public void onError(String error) {
                callback.onError("Failed to submit final transcript: " + error);
            }
        });
    }

    // --- Interfaces ---

    // Callback for loading the initial transcript JSON
    public interface TranscriptCallback {
        void onTranscriptLoaded(String transcriptJson);
        void onError(String errorMessage);
    }

    // General operation callback (for submit)
    public interface OperationCallback {
        void onSuccess();
        void onError(String errorMessage);
    }

}