package com.example.therapyai.data.repository;

import android.util.Log;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.remote.ApiServiceProvider;
import com.example.therapyai.data.remote.TherapyApiService;
import com.example.therapyai.data.remote.models.ProcessedDataEntry;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProcessedDataRepository {
    private static final String TAG = "ProcessedDataRepository";
    private static ProcessedDataRepository instance;
    private final TherapyApiService apiService;
    private final MutableLiveData<List<ProcessedDataEntry>> pendingDataLiveData = new MutableLiveData<>();
    private final MutableLiveData<Integer> pendingCountLiveData = new MutableLiveData<>(0);

    private ProcessedDataRepository() {
        apiService = ApiServiceProvider.getInstance();
    }

    public static synchronized ProcessedDataRepository getInstance() {
        if (instance == null) {
            instance = new ProcessedDataRepository();
        }
        return instance;
    }

    public LiveData<List<ProcessedDataEntry>> getPendingData() {
        refreshPendingData();
        return pendingDataLiveData;
    }

    public LiveData<Integer> getPendingCount() {
        return pendingCountLiveData;
    }

    public void refreshPendingData() {
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            Log.d(TAG, "No token available, user might be logged out");
            pendingDataLiveData.setValue(null);
            pendingCountLiveData.setValue(0);
            return;
        }

        apiService.getPendingData("Bearer " + token).enqueue(new Callback<List<ProcessedDataEntry>>() {
            @Override
            public void onResponse(Call<List<ProcessedDataEntry>> call, Response<List<ProcessedDataEntry>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    pendingDataLiveData.setValue(response.body());
                    pendingCountLiveData.setValue(response.body().size());
                    Log.d(TAG, "Pending data updated: " + response.body().size() + " items");
                } else {
                    Log.e(TAG, "Failed to get pending data: " + response.code());
                    pendingDataLiveData.setValue(null);
                }
            }

            @Override
            public void onFailure(Call<List<ProcessedDataEntry>> call, Throwable t) {
                Log.e(TAG, "Network error when getting pending data", t);
                pendingDataLiveData.setValue(null);
            }
        });
    }

    public void getProcessedDataDetails(String dataId, final ProcessedDataCallback callback) {
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            callback.onError("No token available");
            return;
        }

        apiService.getProcessedDataDetails("Bearer " + token, dataId).enqueue(new Callback<ProcessedDataEntry>() {
            @Override
            public void onResponse(Call<ProcessedDataEntry> call, Response<ProcessedDataEntry> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onDataLoaded(response.body());
                } else {
                    callback.onError("Failed to get data details: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<ProcessedDataEntry> call, Throwable t) {
                callback.onError("Network error: " + t.getMessage());
            }
        });
    }

    public void markDataAsViewed(String dataId, final OperationCallback callback) {
        String token = EphemeralPrefs.getInstance().getSessionToken();
        if (token == null) {
            callback.onError("No token available");
            return;
        }

        apiService.markDataAsViewed("Bearer " + token, dataId).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess();
                    refreshPendingData(); // Refresh the pending data count
                } else {
                    callback.onError("Failed to mark data as viewed: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                callback.onError("Network error: " + t.getMessage());
            }
        });
    }

    public interface ProcessedDataCallback {
        void onDataLoaded(ProcessedDataEntry data);
        void onError(String errorMessage);
    }

    public interface OperationCallback {
        void onSuccess();
        void onError(String errorMessage);
    }
}