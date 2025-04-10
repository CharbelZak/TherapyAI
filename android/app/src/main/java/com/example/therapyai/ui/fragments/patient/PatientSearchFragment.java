package com.example.therapyai.ui.fragments.patient;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;


import com.example.therapyai.R;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.local.models.SessionSummary;
import com.example.therapyai.data.local.models.SearchItem;
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.ui.search.SessionActivity;
import com.example.therapyai.ui.adapters.SearchAdapter;
import androidx.appcompat.widget.SearchView;
import android.view.inputmethod.InputMethodManager;

import java.util.Locale;

import java.util.ArrayList;
import java.util.List;

public class PatientSearchFragment extends Fragment {

    private static final String TAG = "PatientSearchFragment";

    private SearchRepository searchRepository;
    private RecyclerView rvSessionHistory;
    private SearchAdapter adapter;
    private ProgressBar progressBar;
    private TextView tvEmptyState;
    private SearchView searchViewPatient; // Add SearchView for patient

    private final List<SessionSummary> fullSessionsList = new ArrayList<>(); // Store all fetched sessions
    private final List<SessionSummary> displayedSessionsList = new ArrayList<>(); // Sessions currently shown (filtered)
    private boolean isLoading = false;
    private String patientId;


    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        searchRepository = SearchRepository.getInstance();

        patientId = SessionManager.getInstance().getUserId();
        if (patientId == null || patientId.isEmpty()) {
            Log.e(TAG, "Could not retrieve logged-in patient ID.");
        }
        Log.d(TAG,"Patient ID retrieved: " + patientId);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_patient_history, container, false); // Use the correct layout

        rvSessionHistory = view.findViewById(R.id.rvSessionHistory);
        progressBar = view.findViewById(R.id.progressBar);
        tvEmptyState = view.findViewById(R.id.tvEmptyState);
        searchViewPatient = view.findViewById(R.id.searchViewPatient); // Find the new SearchView

        setupRecyclerView();
        setupSearchView(); // Setup the new SearchView

        if (patientId != null && !patientId.isEmpty()) {
            fetchPatientSessions();
        } else {
            showErrorState(getString(R.string.error_cannot_load_history_no_id));
        }

        return view;
    }

    private void setupSearchView() {
        searchViewPatient.setIconifiedByDefault(false);
        searchViewPatient.setQueryHint(getString(R.string.search_session_history_hint)); // Add this string resource
        searchViewPatient.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                filterSessions(query);
                hideKeyboard();
                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                filterSessions(newText);
                return true; // Handle filtering as user types
            }
        });
    }

    private void setupRecyclerView() {
        adapter = new SearchAdapter(requireContext(), new SearchAdapter.OnItemClickListener() {
            @Override
            public void onProfileClick(com.example.therapyai.data.local.models.Profile profile) {
                Log.w(TAG, "onProfileClick called unexpectedly in PatientSearchFragment.");
            }

            @Override
            public void onSessionClick(SessionSummary sessionSummary) {
                Log.d(TAG, "Session clicked: " + sessionSummary.getId());
                Intent intent = new Intent(requireContext(), SessionActivity.class);
                intent.putExtra(SessionActivity.EXTRA_SESSION_ID, sessionSummary.getId());
                intent.putExtra(SessionActivity.EXTRA_PATIENT_ID, patientId);
                intent.putExtra(SessionActivity.EXTRA_THERAPIST_ID, sessionSummary.getTherapistId());
                startActivity(intent);
            }
        });

        rvSessionHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvSessionHistory.setAdapter(adapter);
    }

    private void fetchPatientSessions() {
        if (isLoading || patientId == null || patientId.isEmpty()) return;

        Log.d(TAG, "Fetching sessions for patient ID: " + patientId);
        isLoading = true;
        progressBar.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        rvSessionHistory.setVisibility(View.GONE);
        fullSessionsList.clear();
        displayedSessionsList.clear();
        updateSessionListUI();

        String query = "patientId:" + patientId;

        searchRepository.performSessionSearch(query, new SearchRepository.SessionSearchCallback() {
            @Override
            public void onSessionsFound(List<SessionSummary> sessionSummaries) {
                if (!isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    isLoading = false;
                    progressBar.setVisibility(View.GONE);
                    Log.d(TAG, "Sessions found: " + sessionSummaries.size());
                    fullSessionsList.clear();
                    fullSessionsList.addAll(sessionSummaries);
                    filterSessions(searchViewPatient.getQuery().toString());

                    if (fullSessionsList.isEmpty()) {
                        showEmptyState(getString(R.string.patient_no_sessions_found));
                    } else if (displayedSessionsList.isEmpty() && !searchViewPatient.getQuery().toString().isEmpty()) {
                        showEmptyState(getString(R.string.patient_no_sessions_match_filter));
                    } else {
                        rvSessionHistory.setVisibility(View.VISIBLE);
                        tvEmptyState.setVisibility(View.GONE);
                    }
                });
            }

            @Override
            public void onError(String error) {
                if (!isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    isLoading = false;
                    progressBar.setVisibility(View.GONE);
                    showErrorState(getString(R.string.error_fetching_sessions, error));
                    updateSessionListUI();
                });
            }
        });
    }

    private void filterSessions(String query) {
        displayedSessionsList.clear();
        String lowerCaseQuery = query.toLowerCase(Locale.getDefault());

        if (lowerCaseQuery.isEmpty()) {
            displayedSessionsList.addAll(fullSessionsList);
        } else {
            for (SessionSummary summary : fullSessionsList) {
                if ((summary.getTitle() != null && summary.getTitle().toLowerCase(Locale.getDefault()).contains(lowerCaseQuery)) ||
                        (summary.getDescriptionPreview() != null && summary.getDescriptionPreview().toLowerCase(Locale.getDefault()).contains(lowerCaseQuery))) {
                    displayedSessionsList.add(summary);
                }
            }
        }
        updateSessionListUI();

        if (!isLoading) {
            if (fullSessionsList.isEmpty()) {
                showEmptyState(getString(R.string.patient_no_sessions_found));
            } else if (displayedSessionsList.isEmpty()) {
                showEmptyState(getString(R.string.patient_no_sessions_match_filter));
            } else {
                rvSessionHistory.setVisibility(View.VISIBLE);
                tvEmptyState.setVisibility(View.GONE);
            }
        }
    }

    private void updateSessionListUI() {
        if (!isAdded()) return;

        List<SearchItem> newList = new ArrayList<>();

        newList.add(new SearchItem(
                SearchItem.TYPE_HEADER_SESSIONS,
                getString(R.string.session_history_title),
                isLoading
        ));

        if (!isLoading) {
            for (SessionSummary s : displayedSessionsList) {
                newList.add(new SearchItem(s));
            }
        }

        adapter.setItems(newList);

        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        if (!isLoading) {
            if (fullSessionsList.isEmpty()){
                showEmptyState(getString(R.string.patient_no_sessions_found));
            } else if (displayedSessionsList.isEmpty() && !searchViewPatient.getQuery().toString().isEmpty()) {
                showEmptyState(getString(R.string.patient_no_sessions_match_filter));
            } else if (displayedSessionsList.isEmpty() && searchViewPatient.getQuery().toString().isEmpty()){
                showEmptyState(getString(R.string.patient_no_sessions_found));
            }
            else {
                rvSessionHistory.setVisibility(View.VISIBLE);
                tvEmptyState.setVisibility(View.GONE);
            }
        } else {
            rvSessionHistory.setVisibility(View.GONE);
            tvEmptyState.setVisibility(View.GONE);
        }
    }

    private void showErrorState(String errorMessage) {
        isLoading = false; // Ensure loading is stopped
        progressBar.setVisibility(View.GONE);
        rvSessionHistory.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText(errorMessage);
        Log.e(TAG, "Displaying error state: " + errorMessage);
        // Optionally clear lists
        fullSessionsList.clear();
        displayedSessionsList.clear();
        updateSessionListUI();
    }

    private void showEmptyState(String message) {
        progressBar.setVisibility(View.GONE);
        rvSessionHistory.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText(message);
    }


    private void hideKeyboard() {
        if (getContext() == null || getActivity() == null) return;
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        View view = getActivity().getCurrentFocus();
        if (view == null) {
            view = new View(getContext());
        }
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
        if (searchViewPatient != null) {
            searchViewPatient.clearFocus();
        }
    }
}
