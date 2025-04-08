// --- START OF FILE PatientSearchFragment.java ---
package com.example.therapyai.ui.fragments.patient;

import android.content.Intent;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider; // Consider using a ViewModel
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView; // To show empty state
import android.widget.Toast;

import com.example.therapyai.R;
// Import NEW models and adapter
import com.example.therapyai.data.local.SessionManager; // To get logged-in user ID
import com.example.therapyai.data.local.models.SessionSummary;
import com.example.therapyai.data.local.models.SearchItem; // Still used to structure list with header
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.ui.search.SessionActivity; // Use new activity
import com.example.therapyai.ui.adapters.SearchAdapter; // Use updated adapter

import java.util.ArrayList;
import java.util.List;

public class PatientSearchFragment extends Fragment {

    private static final String TAG = "PatientSearchFragment";

    private SearchRepository searchRepository;
    private RecyclerView rvSessionHistory; // Renamed for clarity
    private SearchAdapter adapter;
    private ProgressBar progressBar;
    private TextView tvEmptyState; // To show "No sessions yet"

    private final List<SessionSummary> sessionsList = new ArrayList<>();
    private boolean isLoading = false;
    private String patientId; // Store the logged-in patient's ID

    // Consider a ViewModel for lifecycle management
    // private PatientHistoryViewModel historyViewModel;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        searchRepository = SearchRepository.getInstance();
//         historyViewModel = new ViewModelProvider(this).get(PatientHistoryViewModel.class);

        patientId = SessionManager.getInstance().getUserId();
        if (patientId == null || patientId.isEmpty()) {
            Log.e(TAG, "Could not retrieve logged-in patient ID.");
            // Handle error appropriately - maybe show an error message and disable functionality
        }
        Log.d(TAG,"Patient ID retrieved: " + patientId);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        // Use a simpler layout, e.g., fragment_patient_history.xml (create this)
        View view = inflater.inflate(R.layout.fragment_patient_history, container, false);

        rvSessionHistory = view.findViewById(R.id.rvSessionHistory);
        progressBar = view.findViewById(R.id.progressBar);
        tvEmptyState = view.findViewById(R.id.tvEmptyState); // Add this TextView to the layout

        setupRecyclerView();

        // Fetch data if patientId is available
        if (patientId != null && !patientId.isEmpty()) {
            fetchPatientSessions();
        } else {
            showErrorState(getString(R.string.error_cannot_load_history_no_id));
        }

        return view;
    }

    private void setupRecyclerView() {
        // Note: SearchAdapter now takes SessionSummary
        adapter = new SearchAdapter(requireContext(), new SearchAdapter.OnItemClickListener() {
            @Override
            public void onProfileClick(com.example.therapyai.data.local.models.Profile profile) {
                // Patient shouldn't see other profiles here, this shouldn't be called.
                Log.w(TAG, "onProfileClick called unexpectedly in PatientSearchFragment.");
            }

            @Override
            public void onSessionClick(SessionSummary sessionSummary) {
                // Launch session detail activity
                Log.d(TAG, "Session clicked: " + sessionSummary.getId());
                Intent intent = new Intent(requireContext(), SessionActivity.class);
                intent.putExtra(SessionActivity.EXTRA_SESSION_ID, sessionSummary.getId());
                // Pass IDs - Patient ID should match the logged-in user's ID
                intent.putExtra(SessionActivity.EXTRA_PATIENT_ID, patientId);
                intent.putExtra(SessionActivity.EXTRA_THERAPIST_ID, sessionSummary.getTherapistId());
                startActivity(intent);
            }
        });

        rvSessionHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvSessionHistory.setAdapter(adapter);
    }

    private void fetchPatientSessions() {
        if (isLoading) return; // Prevent multiple fetches

        Log.d(TAG, "Fetching sessions for patient ID: " + patientId);
        isLoading = true;
        progressBar.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE); // Hide empty state while loading
        sessionsList.clear();
        updateSessionListUI(); // Show loading state in the list

        // Use the search repository. We need a query format the backend understands
        // to fetch sessions *only* for this patient.
        // Example: "patientId:user123" or similar. Adjust based on your API.
        String query = "patientId:" + patientId; // MODIFY THIS QUERY FORMAT AS NEEDED

        searchRepository.performSessionSearch(query, new SearchRepository.SessionSearchCallback() {
            @Override
            public void onSessionsFound(List<SessionSummary> sessionSummaries) {
                if (!isAdded() || getActivity() == null) return; // Check fragment state
                getActivity().runOnUiThread(() -> {
                    isLoading = false;
                    progressBar.setVisibility(View.GONE);
                    Log.d(TAG, "Sessions found: " + sessionSummaries.size());
                    sessionsList.clear(); // Clear before adding new results
                    sessionsList.addAll(sessionSummaries);
                    updateSessionListUI(); // Update adapter with results

                    // Show empty state message if list is empty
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

    // Simplified UI update for only showing sessions
    private void updateSessionListUI() {
        if (!isAdded()) return;

        List<SearchItem> newList = new ArrayList<>();

        // Session Header (Optional, could remove if it's just a list)
        newList.add(new SearchItem(
                SearchItem.TYPE_HEADER_SESSIONS,
                getString(R.string.session_history_title), // Use string resource
                isLoading
        ));

        // Session items
        if (!isLoading || !sessionsList.isEmpty()) {
            for (SessionSummary s : sessionsList) {
                newList.add(new SearchItem(s));
            }
        }

        adapter.setItems(newList);
    }

    private void showErrorState(String errorMessage) {
        progressBar.setVisibility(View.GONE);
        rvSessionHistory.setVisibility(View.GONE); // Hide the list on error
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText(errorMessage);
        Log.e(TAG, "Displaying error state: " + errorMessage);
        // Optionally show a retry button
    }
}
// --- END OF FILE PatientSearchFragment.java ---