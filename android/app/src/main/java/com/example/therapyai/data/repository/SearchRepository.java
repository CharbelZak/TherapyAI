package com.example.therapyai.data.repository;

import android.util.Log;

import com.example.therapyai.data.remote.TherapyApiImpl;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.remote.models.DataEntryResponse;
import com.example.therapyai.data.remote.models.ProfileResponse;

import java.util.ArrayList;
import java.util.List;
public class SearchRepository {

    private static SearchRepository instance;
    private final TherapyApiImpl apiImpl;


    private SearchRepository(TherapyApiImpl apiImpl) {
        this.apiImpl = apiImpl;
    }

    public static synchronized void init(boolean useMockData) {
        if (instance == null) {
            instance = new SearchRepository(TherapyApiImpl.getInstance(useMockData));
        }
    }

    public static synchronized SearchRepository getInstance() {
        if (instance == null) {
            throw new IllegalStateException("SearchRepository not initialized!");
        }
        return instance;
    }

    public interface SearchCallback {
        void onSearchComplete(List<Profile> profiles, List<DataEntry> dataEntries);

        void onError(String error);
    }

    public interface ProfileSearchCallback {
        void onProfilesFound(List<Profile> profiles);
        void onError(String error);
    }

    public interface DataEntrySearchCallback {
        void onDataEntriesFound(List<DataEntry> dataEntries);
        void onError(String error);
    }

    public void performProfileSearch(String query, ProfileSearchCallback callback) {
        apiImpl.searchProfiles(query, new TherapyApiImpl.ApiCallback<List<ProfileResponse>>() {
            @Override
            public void onSuccess(List<ProfileResponse> result) {
                List<Profile> profiles = convertToProfiles(result);
//                Log.d("SearchRepo", "profiles: " + profiles);
                Log.d("SearchRepo", "callback: " + callback);
                Log.d("SearchRepo", "Size profiles: " + profiles.size());
                callback.onProfilesFound(profiles);
            }

            @Override
            public void onError(String errorMsg) {
                callback.onError(errorMsg);
            }
        });
    }

    public void performDataEntrySearch(String query, DataEntrySearchCallback callback) {
        apiImpl.searchDataEntries(query, new TherapyApiImpl.ApiCallback<List<DataEntryResponse>>() {
            @Override
            public void onSuccess(List<DataEntryResponse> result) {
                List<DataEntry> dataEntries = convertToDataEntries(result);
//                Log.d("SearchRepo", "dataEntries: " + dataEntries);
                Log.d("SearchRepo", "callback: " + callback);
                Log.d("SearchRepo", "Size dataEntries: " + dataEntries.size());
                callback.onDataEntriesFound(dataEntries);
            }

            @Override
            public void onError(String errorMsg) {
                callback.onError(errorMsg);
            }
        });
    }



//    public void performSearch(String query, SearchCallback callback) {
//        CountDownLatch latch = new CountDownLatch(2);
//        AtomicReference<List<Profile>> profiles = new AtomicReference<>();
//        AtomicReference<List<DataEntry>> dataEntries = new AtomicReference<>();
//        AtomicReference<String> error = new AtomicReference<>();
//        Log.d("SearchRepo", "Using search");
//        Log.d("SearchRepo", "Query: " + query);
//        Log.d("SearchRepo", "Callback: " + callback);
//
//        // Search profiles
//        apiImpl.searchProfiles(query, new TherapyApiImpl.ApiCallback<List<ProfileResponse>>() {
//            @Override
//            public void onSuccess(List<ProfileResponse> result) {
//                profiles.set(convertToProfiles(result));
//                latch.countDown();
//            }
//
//            @Override
//            public void onError(String errorMsg) {
//                error.set(errorMsg);
//                latch.countDown();
//            }
//        });
//
//        // Search data entries
//        apiImpl.searchDataEntries(query, new TherapyApiImpl.ApiCallback<List<DataEntryResponse>>() {
//            @Override
//            public void onSuccess(List<DataEntryResponse> result) {
//                Log.d("SearchRepo", "Data entries: " + result);
//                Log.d("SearchRepo", "Data entries: " + convertToDataEntries(result));
//                Log.d("SearchRepo", "searchDataEntries - onSuccess");
//                dataEntries.set(convertToDataEntries(result));
//                latch.countDown();
//            }
//
//            @Override
//            public void onError(String errorMsg) {
//                error.set(errorMsg);
//                latch.countDown();
//            }
//        });
//
//        // Wait for both calls to complete
//        new Thread(() -> {
//            try {
//                latch.await();
//                if (error.get() != null) {
//                    callback.onError(error.get());
//                } else {
//                    callback.onSearchComplete(profiles.get(), dataEntries.get());
//                }
//            } catch (InterruptedException e) {
//                callback.onError("Search interrupted: " + e.getMessage());
//            }
//        }).start();
//    }


    private List<Profile> convertToProfiles(List<ProfileResponse> responses) {
        List<Profile> profiles = new ArrayList<>();
        for (ProfileResponse response : responses) {
            Profile profile = new Profile(
                    response.getId(),
                    response.getName(),
                    response.getAge(),
                    response.getNationalId(),
                    response.getPictureUrl(),
                    response.getDataEntryIds()
            );
            profiles.add(profile);
        }
        return profiles;
    }


    private List<DataEntry> convertToDataEntries(List<DataEntryResponse> responses) {
        List<DataEntry> dataEntries = new ArrayList<>();
        for (DataEntryResponse response : responses) {
            DataEntry dataEntry = new DataEntry(
                    response.getId(),
                    response.getName(),
                    response.getPatientId(),
                    response.getTherapistId(),
                    response.getTitle(),
                    response.getDescription(),
                    response.getDate(),
                    response.getSessionType()
            );
            dataEntries.add(dataEntry);
        }
        return dataEntries;
    }


}
