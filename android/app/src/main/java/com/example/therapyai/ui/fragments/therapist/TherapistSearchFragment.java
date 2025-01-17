package com.example.therapyai.ui.fragments.therapist;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SearchView;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ProgressBar;
import android.widget.Toast;

import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.SearchItem;
import com.example.therapyai.data.repository.DataRepository;
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.ui.fragments.DataEntryAdapter;
import com.example.therapyai.ui.fragments.ProfileAdapter;
import com.example.therapyai.ui.search.DataEntryActivity;
import com.example.therapyai.ui.search.ProfileActivity;
import com.example.therapyai.ui.search.SearchAdapter;

import java.util.ArrayList;
import java.util.List;

public class TherapistSearchFragment extends Fragment {
    private SearchRepository searchRepository;
    private RecyclerView rvSearchResults;
    private SearchAdapter adapter;
    private ProgressBar progressBar;
//    private int profileHeaderPosition = -1;
//    private int sessionHeaderPosition = -1;

    private final List<Profile> profilesList = new ArrayList<>();
    private final List<DataEntry> sessionsList = new ArrayList<>();
    private SearchView searchView;
    private List<SearchItem> unifiedList = new ArrayList<>();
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
        rvSearchResults = view.findViewById(R.id.rvSearchResults);
        progressBar = view.findViewById(R.id.ProgressBar);

        searchView.setIconifiedByDefault(false); // Ensure it's expanded
        searchView.setQueryHint("Search Keywords");

        // Set up listeners as before
        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                performSearch(query);
                hideKeyboard();
                return true;
            }
            @Override
            public boolean onQueryTextChange(String newText) {
                return false;
            }
        });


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


        return view;
    }

    private void performSearch(String query) {
        // Show global spinner (optional)
        progressBar.setVisibility(View.VISIBLE);

        // Reset loading states
        profilesLoading = true;
        sessionsLoading = true;

        // Clear the sub-lists
        profilesList.clear();
        sessionsList.clear();

        // Immediately show an initial UI with empty lists if you want
        updateUnifiedList();

        // 1) Fetch profiles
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

        // 2) Fetch sessions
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

        // 1) Profile Header
        SearchItem profileHeader = new SearchItem(
                SearchItem.TYPE_HEADER_PROFILES,
                "Profiles",
                profilesLoading  // show spinner if still loading
        );
        newList.add(profileHeader);

        // 2) Profile items
        for (Profile p : profilesList) {
            newList.add(new SearchItem(p));
        }

        // 3) Sessions Header
        SearchItem sessionHeader = new SearchItem(
                SearchItem.TYPE_HEADER_SESSIONS,
                "Sessions",
                sessionsLoading
        );
        newList.add(sessionHeader);

        // 4) Session items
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
//
//    private void performSearch(String query) {
//        // Optional global spinner
//        progressBar.setVisibility(View.VISIBLE);
//        profilesLoading = true;
//        sessionsLoading = true;
//
//        // Clear old items
//        unifiedList.clear();
//
//        // 1) Insert “Profiles” header item
//        SearchItem profileHeader = new SearchItem(
//                SearchItem.TYPE_HEADER_PROFILES,
//                "Profiles",
//                true  // show progress
//        );
//        unifiedList.add(profileHeader);
//        profileHeaderPosition = 0;
//
//        // 2) Insert “Sessions” header item
//        SearchItem sessionHeader = new SearchItem(
//                SearchItem.TYPE_HEADER_SESSIONS,
//                "Sessions",
//                true  // show progress
//        );
//        unifiedList.add(sessionHeader);
//        sessionHeaderPosition = 1;
//
//        // This is the starting list. Show it.
//        adapter.setItems(new ArrayList<>(unifiedList));
//
//        // Then call for each dataset:
//        searchRepository.performProfileSearch(query, new SearchRepository.ProfileSearchCallback() {
//            @Override
//            public void onProfilesFound(List<Profile> profiles) {
//                requireActivity().runOnUiThread(() -> {
//                    Log.d("Search", "Profiles found: " + profiles.size());
//                    profilesLoading = false;
//                    // Insert each profile item after the “Profiles” header
//                    int insertPos = profileHeaderPosition + 1;
//                    for (Profile p : profiles) {
//                        unifiedList.add(insertPos, new SearchItem(p));
//                        insertPos++;
//                    }
//                    // Turn off the header spinner
//                    unifiedList.get(profileHeaderPosition).setShowProgress(false);
//
//                    // Refresh adapter
//                    adapter.setItems(new ArrayList<>(unifiedList));
//
//                    hideGlobalProgressIfDone();
//                });
//            }
//
//            @Override
//            public void onError(String error) {
//                requireActivity().runOnUiThread(() -> {
//                    profilesLoading = false;
//                    Toast.makeText(requireContext(), "Profile search error: " + error, Toast.LENGTH_SHORT).show();
//                    // Turn off header spinner anyway
//                    unifiedList.get(profileHeaderPosition).setShowProgress(false);
//                    adapter.setItems(new ArrayList<>(unifiedList));
//                    hideGlobalProgressIfDone();
//                });
//            }
//        });
//
//        searchRepository.performDataEntrySearch(query, new SearchRepository.DataEntrySearchCallback() {
//            @Override
//            public void onDataEntriesFound(List<DataEntry> dataEntries) {
//                requireActivity().runOnUiThread(() -> {
//                    Log.d("Search", "dataEntries found: " + dataEntries.size());
//                    sessionsLoading = false;
//                    // Insert each session item after the “Sessions” header
//                    int insertPos = sessionHeaderPosition + 1;
//                    for (DataEntry d : dataEntries) {
//                        unifiedList.add(insertPos, new SearchItem(d));
//                        insertPos++;
//                    }
//                    // Turn off the header spinner
//                    unifiedList.get(sessionHeaderPosition).setShowProgress(false);
//
//                    adapter.setItems(new ArrayList<>(unifiedList));
//
//                    hideGlobalProgressIfDone();
//                });
//            }
//
//            @Override
//            public void onError(String error) {
//                requireActivity().runOnUiThread(() -> {
//                    sessionsLoading = false;
//                    Toast.makeText(requireContext(), "DataEntry search error: " + error, Toast.LENGTH_SHORT).show();
//
//                    unifiedList.get(sessionHeaderPosition).setShowProgress(false);
//                    adapter.setItems(new ArrayList<>(unifiedList));
//                    hideGlobalProgressIfDone();
//                });
//            }
//        });
//    }


    private void hideGlobalProgressIfDone() {
        if (!profilesLoading && !sessionsLoading) {
            progressBar.setVisibility(View.GONE);
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        View view = requireActivity().getCurrentFocus();
        if (view == null) {
            view = new View(requireContext());
        }
        imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

}


//public class TherapistSearchFragment extends Fragment implements ProfileAdapter.OnEntryInteractionListener, DataEntryAdapter.OnEntryInteractionListener {
//
//    private SearchRepository searchRepository;
//    private RecyclerView rvProfiles, rvDataEntries;
//    private ProfileAdapter profileAdapter;
//    private DataEntryAdapter dataEntryAdapter;
//    private ProgressBar progressBar;
//
//    private boolean profilesLoading = false;
//    private boolean dataEntriesLoading = false;
//
//    @Override
//    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
//        View view = inflater.inflate(R.layout.fragment_therapist_search, container, false);
//
//        searchRepository = TherapyAIApp.getInstance().getSearchRepository();
//
//        // Initialize RecyclerViews and ProgressBar
//        rvProfiles = view.findViewById(R.id.rvProfiles);
//        rvDataEntries = view.findViewById(R.id.rvDataEntries);
//        progressBar = view.findViewById(R.id.ProgressBar);
//
//        setupProfileRecyclerView();
//        setupDataRecyclerView();
//        setupMenuProvider();
//
//        return view;
//    }
//
//    private void setupProfileRecyclerView() {
//
//        rvProfiles.setLayoutManager(new LinearLayoutManager(requireContext()));
//        profileAdapter = new ProfileAdapter(requireContext(), this);
//        rvProfiles.setAdapter(profileAdapter);
//
//        // Remove default padding/margin
//        rvProfiles.setPadding(0, 0, 0, 0);
//        rvProfiles.setClipToPadding(true);
//
////        // Add divider decoration
////        rvProfiles.addItemDecoration(new CardDividerDecoration(requireContext()));
//
//    }
//
//    private void setupDataRecyclerView() {
//        rvDataEntries.setLayoutManager(new LinearLayoutManager(requireContext()));
//        dataEntryAdapter = new DataEntryAdapter(requireContext(), this);
//        rvDataEntries.setAdapter(dataEntryAdapter);
//
//        // Remove default padding/margin
//        rvDataEntries.setPadding(0, 0, 0, 0);
//        rvDataEntries.setClipToPadding(true);
//
////        // Add divider decoration
////        rvDataEntries.addItemDecoration(new CardDividerDecoration(requireContext()));
//    }
//
//    private void setupMenuProvider() {
//        MenuHost menuHost = requireActivity();
//        menuHost.addMenuProvider(new MenuProvider() {
//            @Override
//            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
//                menuInflater.inflate(R.menu.menu_data_fragment, menu);
//
//                MenuItem searchItem = menu.findItem(R.id.action_search);
//                SearchView searchView = (SearchView) searchItem.getActionView();
//
//                searchView.setQueryHint("Search Keywords");
//                searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
//                    @Override
//                    public boolean onQueryTextSubmit(String query) {
//                        Log.d("Search", "onQueryTextSubmit - Query: " + query);
//                        performSearch(query);
//                        return true;
//                    }
//
//                    @Override
//                    public boolean onQueryTextChange(String newText) {
//                        return false; // Only trigger search on submit
//                    }
//                });
//
//                searchItem.setOnActionExpandListener(new MenuItem.OnActionExpandListener() {
//                    @Override
//                    public boolean onMenuItemActionExpand(MenuItem item) {
//                        return true;
//                    }
//
//                    @Override
//                    public boolean onMenuItemActionCollapse(MenuItem item) {
//                        // Clear data when search is collapsed
//                        performSearch("");
//                        return true;
//                    }
//                });
//            }
//
//            @Override
//            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
//                return false;
//            }
//        }, getViewLifecycleOwner());
//    }
//
////    private void performSearch(String query) {
////        progressBar.setVisibility(View.VISIBLE);
////
////        searchRepository.performSearch(query, new SearchRepository.SearchCallback() {
////            @Override
////            public void onSearchComplete(List<Profile> profiles, List<DataEntry> dataEntries) {
////                requireActivity().runOnUiThread(() -> {
////                    profileAdapter.setProfiles(profiles);
////                    dataEntryAdapter.setDataEntries(dataEntries);
////                    progressBar.setVisibility(View.GONE);
////                });
////            }
////
////            @Override
////            public void onError(String error) {
////                requireActivity().runOnUiThread(() -> {
////                    Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show();
////                    progressBar.setVisibility(View.GONE);
////                });
////            }
////        });
////    }
//
//    private void performSearch(String query) {
//        // Show progress bar (or you can show partial spinners if you prefer)
//        progressBar.setVisibility(View.VISIBLE);
//        profilesLoading = true;
//        dataEntriesLoading = true;
//
//        // Clear old data if you want a fresh UI before new results:
//        profileAdapter.setProfiles(new ArrayList<>());
//        dataEntryAdapter.setDataEntries(new ArrayList<>());
//
//        // 1) Call profile search
//        searchRepository.performProfileSearch(query, new SearchRepository.ProfileSearchCallback() {
//            @Override
//            public void onProfilesFound(List<Profile> profiles) {
//                // Update UI on main thread
//                requireActivity().runOnUiThread(() -> {
//                    profileAdapter.setProfiles(profiles);
//                    profilesLoading = false;
//                    Log.d("Search", "Profiles found: " + profiles.size());
//                    hideProgressIfDone();
//                });
//            }
//
//            @Override
//            public void onError(String error) {
//                requireActivity().runOnUiThread(() -> {
//                    Toast.makeText(requireContext(), "Profile search error: " + error, Toast.LENGTH_SHORT).show();
//                    profilesLoading = false;
//                    Log.d("Search", "Profile search error: " + error);
//                    hideProgressIfDone();
//                });
//            }
//        });
//
//        // 2) Call data entry search
//        searchRepository.performDataEntrySearch(query, new SearchRepository.DataEntrySearchCallback() {
//            @Override
//            public void onDataEntriesFound(List<DataEntry> dataEntries) {
//                requireActivity().runOnUiThread(() -> {
//                    dataEntryAdapter.setDataEntries(dataEntries);
//                    dataEntriesLoading = false;
//                    Log.d("Search", "Data entries found: " + dataEntries.size());
//                    hideProgressIfDone();
//                });
//            }
//
//            @Override
//            public void onError(String error) {
//                requireActivity().runOnUiThread(() -> {
//                    Toast.makeText(requireContext(), "DataEntry search error: " + error, Toast.LENGTH_SHORT).show();
//                    dataEntriesLoading = false;
//                    Log.d("Search", "DataEntry search error: " + error);
//                    hideProgressIfDone();
//                });
//            }
//        });
//    }
//
//    private void hideProgressIfDone() {
//        if (!profilesLoading && !dataEntriesLoading) {
//            progressBar.setVisibility(View.GONE);
//        }
//    }
//
//    @Override
//    public void onProfileClick(int position) {
//        // When a profile is clicked:
//        Profile clickedProfile = profileAdapter.getProfiles().get(position);
//
//        // Launch ProfileActivity
//        Intent intent = new Intent(requireContext(), ProfileActivity.class);
//        intent.putExtra("PATIENT_ID", clickedProfile.getId());
//        startActivity(intent);
//    }
//
//    @Override
//    public void onDataEntryClick(int position) {
//        // When a data entry is clicked:
//        DataEntry clickedData = dataEntryAdapter.getDataEntries().get(position);
//
//        // Launch DataEntryActivity
//        Intent intent = new Intent(requireContext(), DataEntryActivity.class);
//        intent.putExtra("DATA_ENTRY_ID", clickedData.getId());
//        intent.putExtra("PATIENT_ID", clickedData.getPatientId());
//        startActivity(intent);
//    }
//
//    interface Callback<T> {
//        void onResult(T data);
//    }
//}


