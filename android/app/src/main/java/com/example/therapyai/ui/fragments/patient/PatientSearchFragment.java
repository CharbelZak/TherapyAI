package com.example.therapyai.ui.fragments.patient;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.widget.SearchView;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.util.Log;
import android.view.LayoutInflater;

import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.Toast;

import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.SearchItem;
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.ui.search.DataEntryActivity;
import com.example.therapyai.ui.search.ProfileActivity;
import com.example.therapyai.ui.search.SearchAdapter;

import java.util.ArrayList;
import java.util.List;

public class PatientSearchFragment extends Fragment {
    private SearchRepository searchRepository;
    private RecyclerView rvSearchResults;
    private SearchAdapter adapter;
    private ProgressBar progressBar;

    private final List<Profile> profilesList = new ArrayList<>();
    private final List<DataEntry> sessionsList = new ArrayList<>();
    private SearchView searchView;
    private boolean profilesLoading = false;
    private boolean sessionsLoading = false;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_therapist_search, container, false);

        searchRepository = TherapyAIApp.getInstance().getSearchRepository();

        rvSearchResults = view.findViewById(R.id.rvSearchResults);
        progressBar = view.findViewById(R.id.ProgressBar);

        // Bind views
        searchView = view.findViewById(R.id.searchView);
        searchView.setVisibility(View.GONE); // patient will be only given their own data
        rvSearchResults = view.findViewById(R.id.rvSearchResults);
        progressBar = view.findViewById(R.id.ProgressBar);


        adapter = new SearchAdapter(requireContext(), new SearchAdapter.OnItemClickListener() {
            @Override
            public void onProfileClick(Profile profile) {
                // Launch profile
                Intent intent = new Intent(requireContext(), ProfileActivity.class);
                intent.putExtra("PATIENT_ID", profile.getId());
                startActivity(intent);
            }

            @Override
            public void onSessionClick(DataEntry dataEntry) {
                // Launch session
                Intent intent = new Intent(requireContext(), DataEntryActivity.class);
                intent.putExtra("DATA_ENTRY_ID", dataEntry.getId());
                intent.putExtra("PATIENT_ID", dataEntry.getPatientId());
                startActivity(intent);
            }
        });

        rvSearchResults.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvSearchResults.setAdapter(adapter);

        performSearch("123123123"); // TODO: implement user credentials fetching

        return view;
    }

    private void performSearch(String query) {
        // Show global spinner
        progressBar.setVisibility(View.VISIBLE);

        // Reset loading states
        profilesLoading = true;
        sessionsLoading = true;

        // Clear the sub-lists
        profilesList.clear();
        sessionsList.clear();

        // Immediately show an initial UI with empty lists
        updateUnifiedList();

        // Fetch profiles
        searchRepository.performProfileSearch(query, new SearchRepository.ProfileSearchCallback() {
            @Override
            public void onProfilesFound(List<Profile> profiles) {
                requireActivity().runOnUiThread(() -> {
                    profilesLoading = false;
                    // Store results
                    profilesList.addAll(profiles);
                    // Rebuild and update the UI
                    updateUnifiedList();
                });
            }

            @Override
            public void onError(String error) {
                requireActivity().runOnUiThread(() -> {
                    profilesLoading = false;
                    Toast.makeText(requireContext(), "Profile search error: " + error, Toast.LENGTH_SHORT).show();
                    // Rebuild with empty (or partial) data
                    updateUnifiedList();
                });
            }
        });

        // Fetch sessions
        searchRepository.performDataEntrySearch(query, new SearchRepository.DataEntrySearchCallback() {
            @Override
            public void onDataEntriesFound(List<DataEntry> dataEntries) {
                requireActivity().runOnUiThread(() -> {
                    sessionsLoading = false;
                    // Store results
                    sessionsList.addAll(dataEntries);
                    // Rebuild and update
                    updateUnifiedList();
                });
            }

            @Override
            public void onError(String error) {
                requireActivity().runOnUiThread(() -> {
                    sessionsLoading = false;
                    Toast.makeText(requireContext(), "DataEntry search error: " + error, Toast.LENGTH_SHORT).show();
                    // Rebuild with partial data
                    updateUnifiedList();
                });
            }
        });
    }

    /**
     * Rebuilds the single "unified" list of items:
     * - Profile header (with progress spinner if profilesLoading == true)
     * - All profiles
     * - Sessions header (with progress spinner if sessionsLoading == true)
     * - All sessions
     *
     * Then calls adapter.setItems(...) so the user sees the updated data.
     */
    private void updateUnifiedList() {
        List<SearchItem> newList = new ArrayList<>();

        // Profile Header
        SearchItem profileHeader = new SearchItem(
                SearchItem.TYPE_HEADER_PROFILES,
                "Profiles",
                profilesLoading  // show spinner if still loading
        );
        newList.add(profileHeader);

        // Profile items
        for (Profile p : profilesList) {
            newList.add(new SearchItem(p));
        }

        // Sessions Header
        SearchItem sessionHeader = new SearchItem(
                SearchItem.TYPE_HEADER_SESSIONS,
                "Sessions",
                sessionsLoading
        );
        newList.add(sessionHeader);

        // Session items
        for (DataEntry d : sessionsList) {
            newList.add(new SearchItem(d));
        }

        // Update the adapter
        adapter.setItems(newList);

        // If both are done loading, hide global spinner
        if (!profilesLoading && !sessionsLoading) {
            progressBar.setVisibility(View.GONE);
        }
    }
}


