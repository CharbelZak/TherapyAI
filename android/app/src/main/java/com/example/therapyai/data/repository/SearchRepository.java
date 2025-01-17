package com.example.therapyai.data.repository;

import com.example.therapyai.data.remote.TherapyApiImpl;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.remote.models.DataEntryResponse;
import com.example.therapyai.data.remote.models.ProfileResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
public class SearchRepository {

        private final TherapyApiImpl apiImpl;

        public SearchRepository(TherapyApiImpl apiImpl) {
            this.apiImpl = apiImpl;
        }

        public interface SearchCallback {
            void onSearchComplete(List<Profile> profiles, List<DataEntry> dataEntries);

            void onError(String error);
        }

        public void performSearch(String query, SearchCallback callback) {
            CountDownLatch latch = new CountDownLatch(2);
            AtomicReference<List<Profile>> profiles = new AtomicReference<>();
            AtomicReference<List<DataEntry>> dataEntries = new AtomicReference<>();
            AtomicReference<String> error = new AtomicReference<>();

            // Search profiles
            apiImpl.searchProfiles(query, new TherapyApiImpl.ApiCallback<List<ProfileResponse>>() {
                @Override
                public void onSuccess(List<ProfileResponse> result) {
                    profiles.set(convertToProfiles(result));
                    latch.countDown();
                }

                @Override
                public void onError(String errorMsg) {
                    error.set(errorMsg);
                    latch.countDown();
                }
            });

            // Search data entries
            apiImpl.searchDataEntries(query, new TherapyApiImpl.ApiCallback<List<DataEntryResponse>>() {
                @Override
                public void onSuccess(List<DataEntryResponse> result) {
                    dataEntries.set(convertToDataEntries(result));
                    latch.countDown();
                }

                @Override
                public void onError(String errorMsg) {
                    error.set(errorMsg);
                    latch.countDown();
                }
            });

            // Wait for both calls to complete
            new Thread(() -> {
                try {
                    latch.await();
                    if (error.get() != null) {
                        callback.onError(error.get());
                    } else {
                        callback.onSearchComplete(profiles.get(), dataEntries.get());
                    }
                } catch (InterruptedException e) {
                    callback.onError("Search interrupted: " + e.getMessage());
                }
            }).start();
        }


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
