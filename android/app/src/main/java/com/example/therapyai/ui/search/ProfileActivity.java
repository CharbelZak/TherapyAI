package com.example.therapyai.ui.search;


import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

import com.example.therapyai.R;
import com.example.therapyai.data.MockData;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.ui.fragments.DataEntryAdapter;

import java.util.ArrayList;
import java.util.List;

public class ProfileActivity extends AppCompatActivity implements DataEntryAdapter.OnEntryInteractionListener {

    private ImageView ivProfilePic;
    private TextView tvName, tvAge;
    private RecyclerView rvProfileDataEntries;
    private DataEntryAdapter dataEntryAdapter;

    private String profileId;
    private Profile currentProfile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        ivProfilePic = findViewById(R.id.ivProfilePic);
        tvName = findViewById(R.id.tvName);
        tvAge = findViewById(R.id.tvAge);
        rvProfileDataEntries = findViewById(R.id.rvProfileDataEntries);

        // Get the profileId from Intent
        profileId = getIntent().getStringExtra("PROFILE_ID");

        // Setup RecyclerView
        dataEntryAdapter = new DataEntryAdapter(this, position -> {
            // onDataEntryClick
            DataEntry clickedData = dataEntryAdapter.getDataEntries().get(position);
            Intent intent = new Intent(ProfileActivity.this, DataEntryActivity.class);
            intent.putExtra("DATA_ENTRY_ID", clickedData.getId());
            intent.putExtra("PATIENT_ID", clickedData.getPatientId());
            startActivity(intent);
        });
        rvProfileDataEntries.setLayoutManager(new LinearLayoutManager(this));
        rvProfileDataEntries.setAdapter(dataEntryAdapter);

        // Fetch profile data
        fetchProfile(profileId);
    }

    private void fetchProfile(String profileId) {
        // Suppose we have a repository or direct API call:
        // Example:
        // MyRepository.getProfile(profileId, new Callback<Profile>() { ... })

        // For illustration, assume an async method:
        new Thread(() -> {
            // Simulate network
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }

            // Fake data for demonstration
            Profile mockProfile = new Profile(profileId, "John Doe", 30, "123456789",
                    "https://example.com/image.jpg",
                    new ArrayList<>());
            // Suppose this user has some dataEntryIds
            mockProfile.getDataEntryIds().add("entry123");
            mockProfile.getDataEntryIds().add("entry456");

            // Done, update UI
            runOnUiThread(() -> {
                currentProfile = mockProfile;
                updateUIWithProfile(currentProfile);

                // Then fetch (or just show) the data entries
                // If you only have entry IDs, you might need a separate call per ID or a bulk fetch
                fetchDataEntriesForProfile(currentProfile.getDataEntryIds());
            });
        }).start();
    }

    private void updateUIWithProfile(Profile profile) {
        tvName.setText(profile.getName());
        tvAge.setText(String.valueOf(profile.getAge()));
        // Load image with Glide or Picasso, e.g.:
        // Glide.with(this).load(profile.getPictureUrl()).into(ivProfilePic);
    }

    private void fetchDataEntriesForProfile(List<String> dataEntryIds) {
        // In real life, you'd do an API call with these IDs
        // For demonstration, just mocking them
        List<DataEntry> results = new ArrayList<>();
        for (String entryId : dataEntryIds) {
            DataEntry e = new DataEntry(
                    entryId,
                    "Data Entry " + entryId,
                    currentProfile.getId(),
                    currentProfile.getId(),
                    "Title",
                    "Description",
                    "Date",
                    "Session Type"
            );
            results.add(e);
        }
        dataEntryAdapter.setDataEntries(results);
    }

    @Override
    public void onDataEntryClick(int position) {
        // (Handled in the adapter's callback above)
    }
}


