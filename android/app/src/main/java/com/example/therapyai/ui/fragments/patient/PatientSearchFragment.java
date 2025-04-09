package com.example.therapyai.ui.fragments.patient;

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

import java.util.ArrayList;
import java.util.List;

public class PatientSearchFragment extends Fragment {

    private static final String TAG = "PatientSearchFragment";

    private SearchRepository searchRepository;
    private RecyclerView rvSessionHistory;
    private SearchAdapter adapter;
    private ProgressBar progressBar;
    private TextView tvEmptyState;

    private final List<SessionSummary> sessionsList = new ArrayList<>();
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
        View view = inflater.inflate(R.layout.fragment_patient_history, container, false);

        rvSessionHistory = view.findViewById(R.id.rvSessionHistory);
        progressBar = view.findViewById(R.id.progressBar);
        tvEmptyState = view.findViewById(R.id.tvEmptyState);

        setupRecyclerView();

        if (patientId != null && !patientId.isEmpty()) {
            fetchPatientSessions();
        } else {
            showErrorState(getString(R.string.error_cannot_load_history_no_id));
        }

        return view;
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
        if (isLoading) return;

        Log.d(TAG, "Fetching sessions for patient ID: " + patientId);
        isLoading = true;
        progressBar.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        sessionsList.clear();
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
                    sessionsList.clear();
                    sessionsList.addAll(sessionSummaries);
                    updateSessionListUI();

                    tvEmptyState.setVisibility(sessionsList.isEmpty() ? View.VISIBLE : View.GONE);
                    tvEmptyState.setText(R.string.patient_no_sessions_found);
                });
            }

            @Override
            public void onError(String error) {
                if (!isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    isLoading = false;
                    showErrorState(getString(R.string.error_fetching_sessions, error));
                });
            }
        });
    }

    private void updateSessionListUI() {
        if (!isAdded()) return;

        List<SearchItem> newList = new ArrayList<>();

        newList.add(new SearchItem(
                SearchItem.TYPE_HEADER_SESSIONS,
                getString(R.string.session_history_title),
                isLoading
        ));

        if (!isLoading || !sessionsList.isEmpty()) {
            for (SessionSummary s : sessionsList) {
                newList.add(new SearchItem(s));
            }
        }

        adapter.setItems(newList);
    }

    private void showErrorState(String errorMessage) {
        progressBar.setVisibility(View.GONE);
        rvSessionHistory.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText(errorMessage);
        Log.e(TAG, "Displaying error state: " + errorMessage);
    }
}
