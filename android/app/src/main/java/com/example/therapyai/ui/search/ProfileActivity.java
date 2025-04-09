package com.example.therapyai.ui.search; // Changed package

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider; // Consider ViewModel
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem; // For back button
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar; // Add progress bar
import android.widget.TextView;
import android.widget.Toast;

import com.bumptech.glide.Glide;
import com.example.therapyai.R;
// Import NEW/Updated models and adapters
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.SessionSummary;
import com.example.therapyai.data.repository.SearchRepository; // Need repository
import com.example.therapyai.ui.adapters.SessionSummaryAdapter; // Use new adapter
import com.example.therapyai.ui.search.SessionActivity; // New session activity
import com.google.android.material.appbar.MaterialToolbar; // For toolbar

import java.util.ArrayList;
import java.util.List;

public class ProfileActivity extends AppCompatActivity {

    public static final String EXTRA_PROFILE_ID = "com.example.therapyai.ui.profile.PROFILE_ID";
    private static final String TAG = "ProfileActivity";

    private ImageView ivProfilePic;
    private TextView tvName, tvAge;
    private RecyclerView rvProfileSessions;
    private SessionSummaryAdapter sessionSummaryAdapter;
    private ProgressBar progressBarProfile, progressBarSessions;
    private MaterialToolbar toolbar;
    private View groupProfileContent;

    private SearchRepository searchRepository;
    private String profileId;
    private Profile currentProfile;



    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        searchRepository = SearchRepository.getInstance();

        profileId = getIntent().getStringExtra(EXTRA_PROFILE_ID);
        if (profileId == null || profileId.isEmpty()) {
            Log.e(TAG, "Profile ID is missing in Intent extras.");
            Toast.makeText(this, R.string.error_missing_profile_id, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        bindViews();
        setupToolbar();
        setupRecyclerView();

        fetchProfile(profileId);
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        ivProfilePic = findViewById(R.id.ivProfilePic);
        tvName = findViewById(R.id.tvName);
        tvAge = findViewById(R.id.tvAge);
        rvProfileSessions = findViewById(R.id.rvProfileSessions);
        progressBarProfile = findViewById(R.id.progressBarProfile);
        progressBarSessions = findViewById(R.id.progressBarSessions);
        groupProfileContent = findViewById(R.id.groupProfileContent);
    }

    private void setupToolbar() {
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
            getSupportActionBar().setTitle(R.string.profile_title);
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }


    private void setupRecyclerView() {
        sessionSummaryAdapter = new SessionSummaryAdapter(this, sessionSummary -> {
            Log.d(TAG, "Session summary clicked: " + sessionSummary.getId());
            Intent intent = new Intent(ProfileActivity.this, SessionActivity.class);
            intent.putExtra(SessionActivity.EXTRA_SESSION_ID, sessionSummary.getId());
            intent.putExtra(SessionActivity.EXTRA_PATIENT_ID, sessionSummary.getPatientId());
            intent.putExtra(SessionActivity.EXTRA_THERAPIST_ID, sessionSummary.getTherapistId());
            startActivity(intent);
        });
        rvProfileSessions.setLayoutManager(new LinearLayoutManager(this));
        rvProfileSessions.setAdapter(sessionSummaryAdapter);
        rvProfileSessions.setNestedScrollingEnabled(false);
    }

    private void fetchProfile(String id) {
        Log.d(TAG, "Fetching profile data for ID: " + id);
        progressBarProfile.setVisibility(View.VISIBLE);
        progressBarSessions.setVisibility(View.VISIBLE);

        searchRepository.performProfileSearch(id, new SearchRepository.ProfileSearchCallback() {
            @Override
            public void onProfilesFound(List<Profile> profiles) {
                runOnUiThread(() -> {
                    if (profiles != null && !profiles.isEmpty()) {
                        currentProfile = profiles.get(0);
                        Log.d(TAG, "Profile found: " + currentProfile.getName());
                        updateUIWithProfile(currentProfile);
                        showProfileLoading(false);
                        fetchSessionsForProfile(currentProfile);
                    } else {
                        Log.w(TAG, "Profile not found for ID: " + profileId);
                        Toast.makeText(ProfileActivity.this, R.string.error_profile_not_found, Toast.LENGTH_LONG).show();
                        showProfileLoading(false);
                        progressBarSessions.setVisibility(View.GONE);
                    }
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    showProfileLoading(false);
                    progressBarSessions.setVisibility(View.GONE);
                    Log.e(TAG, "Error fetching profile: " + error);
                    Toast.makeText(ProfileActivity.this, getString(R.string.error_fetching_profile, error), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void updateUIWithProfile(Profile profile) {
        if (profile == null) return;
        tvName.setText(profile.getName());
        tvAge.setText(getString(R.string.profile_age_format, profile.getAge()));
        Glide.with(this)
                .load(profile.getPictureUrl())
                .placeholder(R.drawable.baseline_account_circle_24)
                .error(R.drawable.baseline_account_circle_24)
                .circleCrop()
                .into(ivProfilePic);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(profile.getName());
        }
    }

    private void showProfileLoading(boolean isLoading) {
        if (progressBarProfile != null) {
            progressBarProfile.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        }
        if (groupProfileContent != null) {
            groupProfileContent.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        }
        if (isLoading && progressBarSessions != null) {
            progressBarSessions.setVisibility(View.VISIBLE);
        }

    }

    private void fetchSessionsForProfile(Profile profile) {
        if (profile == null || profile.getDataEntryIds() == null || profile.getDataEntryIds().isEmpty()) {
            Log.d(TAG, "No session IDs associated with profile: " + profileId);
            progressBarSessions.setVisibility(View.GONE);
            sessionSummaryAdapter.setSessionSummaries(new ArrayList<>()); // Show empty list
            // Optionally show a "No sessions found" message in the UI
            return;
        }

        List<String> sessionIds = profile.getDataEntryIds();
        Log.d(TAG, "Fetching " + sessionIds.size() + " sessions for profile: " + profileId);
        progressBarSessions.setVisibility(View.VISIBLE);


        // TODO: use repository to fetch sessions for profile from backend with something like `GET /sessions/batch?ids=id1,id2,id3` using ids from profile
        String patientIdQuery = "patientId:" + profile.getId();
        searchRepository.performSessionSearch(patientIdQuery, new SearchRepository.SessionSearchCallback() {
            @Override
            public void onSessionsFound(List<SessionSummary> sessionSummaries) {
                runOnUiThread(() -> {
                    progressBarSessions.setVisibility(View.GONE);
                    Log.d(TAG, "Fetched " + sessionSummaries.size() + " session summaries for profile " + profileId);
                    sessionSummaryAdapter.setSessionSummaries(sessionSummaries);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    progressBarSessions.setVisibility(View.GONE);
                    Log.e(TAG, "Error fetching sessions for profile: " + error);
                    Toast.makeText(ProfileActivity.this, getString(R.string.error_fetching_sessions, error), Toast.LENGTH_LONG).show();
                });
            }
        });
    }


}