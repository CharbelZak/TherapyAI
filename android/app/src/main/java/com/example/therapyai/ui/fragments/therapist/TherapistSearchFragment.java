package com.example.therapyai.ui.fragments.therapist;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SearchView;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;

import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.MockData;
import com.example.therapyai.data.local.db.AppDatabase;
import com.example.therapyai.data.local.models.CardItem;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.ui.fragments.DataEntryAdapter;
import com.example.therapyai.ui.fragments.ProfileAdapter;

import java.util.ArrayList;
import java.util.List;

public class TherapistSearchFragment extends Fragment implements ProfileAdapter.OnEntryInteractionListener, DataEntryAdapter.OnEntryInteractionListener {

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
            // Handle profile click
        });
        rvProfiles.setAdapter(profileAdapter);
    }

    private void setupDataRecyclerView() {
        rvDataEntries.setLayoutManager(new LinearLayoutManager(requireContext()));
        dataEntryAdapter = new DataEntryAdapter(requireContext(), position -> {
            // Handle data entry click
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
        // Show ProgressBar
        progressBar.setVisibility(View.VISIBLE);

        // Simulate API calls for profiles and data entries
        fetchProfiles(query, profiles -> {
            profileAdapter.setProfiles(profiles);
            checkIfSearchComplete();
        });

        fetchDataEntries(query, dataEntries -> {
            dataEntryAdapter.setDataEntries(dataEntries);
            checkIfSearchComplete();
        });
    }

    private void checkIfSearchComplete() {
        // If both datasets are loaded, hide the ProgressBar
        if (profileAdapter.getItemCount() > 0 || dataEntryAdapter.getItemCount() > 0) {
            progressBar.setVisibility(View.GONE);
        }
    }

    private void fetchProfiles(String query, Callback<List<Profile>> callback) {
        // Simulate an asynchronous API call for profiles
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


