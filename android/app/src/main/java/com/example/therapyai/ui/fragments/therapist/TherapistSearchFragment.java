package com.example.therapyai.ui.fragments.therapist;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SearchView;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.Toast;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.repository.DataRepository;
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.ui.fragments.DataEntryAdapter;
import com.example.therapyai.ui.fragments.ProfileAdapter;
import com.example.therapyai.ui.search.DataEntryActivity;
import com.example.therapyai.ui.search.ProfileActivity;

import java.util.ArrayList;
import java.util.List;

public class TherapistSearchFragment extends Fragment implements ProfileAdapter.OnEntryInteractionListener, DataEntryAdapter.OnEntryInteractionListener {

    private SearchRepository searchRepository;
    private DataRepository dataRepository;
    private RecyclerView rvProfiles, rvDataEntries;
    private ProfileAdapter profileAdapter;
    private DataEntryAdapter dataEntryAdapter;
    private ProgressBar progressBar;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_therapist_search, container, false);

        // Initialize RecyclerViews and ProgressBar
        rvProfiles = view.findViewById(R.id.rvProfiles);
        rvDataEntries = view.findViewById(R.id.rvDataEntries);
        progressBar = view.findViewById(R.id.ProgressBar);

        setupProfileRecyclerView();
        setupDataRecyclerView();
        setupMenuProvider();

        return view;
    }

    private void setupProfileRecyclerView() {
        rvProfiles.setLayoutManager(new LinearLayoutManager(requireContext()));
        profileAdapter = new ProfileAdapter(requireContext(), position -> {
            // When a profile is clicked:
            Profile clickedProfile = profileAdapter.getProfiles().get(position);

            // Launch ProfileActivity
            Intent intent = new Intent(requireContext(), ProfileActivity.class);
            intent.putExtra("PATIENT_ID", clickedProfile.getId());
            startActivity(intent);
        });
        rvProfiles.setAdapter(profileAdapter);
    }

    private void setupDataRecyclerView() {
        rvDataEntries.setLayoutManager(new LinearLayoutManager(requireContext()));
        dataEntryAdapter = new DataEntryAdapter(requireContext(), position -> {
            // When a data entry is clicked:
            DataEntry clickedData = dataEntryAdapter.getDataEntries().get(position);

            // Launch DataEntryActivity
            Intent intent = new Intent(requireContext(), DataEntryActivity.class);
            intent.putExtra("DATA_ENTRY_ID", clickedData.getId());
            intent.putExtra("PATIENT_ID", clickedData.getPatientId());
            startActivity(intent);
        });
        rvDataEntries.setAdapter(dataEntryAdapter);
    }

    private void setupMenuProvider() {
        MenuHost menuHost = requireActivity();
        menuHost.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_data_fragment, menu);

                MenuItem searchItem = menu.findItem(R.id.action_search);
                SearchView searchView = (SearchView) searchItem.getActionView();

                searchView.setQueryHint("Search profiles or data entries...");
                searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                    @Override
                    public boolean onQueryTextSubmit(String query) {
                        performSearch(query);
                        return true;
                    }

                    @Override
                    public boolean onQueryTextChange(String newText) {
                        return false; // Only trigger search on submit
                    }
                });

                searchItem.setOnActionExpandListener(new MenuItem.OnActionExpandListener() {
                    @Override
                    public boolean onMenuItemActionExpand(MenuItem item) {
                        return true;
                    }

                    @Override
                    public boolean onMenuItemActionCollapse(MenuItem item) {
                        // Clear data when search is collapsed
                        performSearch("");
                        return true;
                    }
                });
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                return false;
            }
        }, getViewLifecycleOwner());
    }

    private void performSearch(String query) {
        progressBar.setVisibility(View.VISIBLE);

        searchRepository.performSearch(query, new SearchRepository.SearchCallback() {
            @Override
            public void onSearchComplete(List<Profile> profiles, List<DataEntry> dataEntries) {
                requireActivity().runOnUiThread(() -> {
                    profileAdapter.setProfiles(profiles);
                    dataEntryAdapter.setDataEntries(dataEntries);
                    progressBar.setVisibility(View.GONE);
                });
            }

            @Override
            public void onError(String error) {
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show();
                    progressBar.setVisibility(View.GONE);
                });
            }
        });
    }

    private void fetchProfiles(String query, Callback<List<Profile>> callback) {
        new Thread(() -> {
            try {
                Thread.sleep(2000); // Simulate network delay
                List<Profile> results = searchProfiles(query); // Fetch or filter profiles
                requireActivity().runOnUiThread(() -> callback.onResult(results));
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void fetchDataEntries(String query, Callback<List<DataEntry>> callback) {
        // Simulate an asynchronous API call for data entries
        new Thread(() -> {
            try {
                Thread.sleep(2000); // Simulate network delay
                List<DataEntry> results = searchDataEntries(query); // Fetch or filter data entries
                requireActivity().runOnUiThread(() -> callback.onResult(results));
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }).start();
    }

    private List<Profile> searchProfiles(String query) {
        // Replace with real API logic
        return new ArrayList<>();
    }

    private List<DataEntry> searchDataEntries(String query) {
        // Replace with real API logic
        return new ArrayList<>();
    }


    @Override
    public void onProfileClick(int position) {

    }

    @Override
    public void onDataEntryClick(int position) {

    }

    interface Callback<T> {
        void onResult(T data);
    }
}


