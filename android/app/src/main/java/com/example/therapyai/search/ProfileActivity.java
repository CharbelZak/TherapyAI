package com.example.therapyai.search;


import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.os.Bundle;
import android.widget.TextView;

import com.example.therapyai.R;
import com.example.therapyai.mockdata.MockData;
import com.example.therapyai.models.DataEntry;
import com.example.therapyai.models.Profile;
import com.example.therapyai.search.SearchAdapter;

import java.util.List;

public class ProfileActivity extends AppCompatActivity {

    private TextView tvProfileName, tvProfileAge, tvProfileNationalId;
    private RecyclerView rvProfileDataEntries;
    private SearchAdapter dataEntryAdapter; // TODO: either re-use or create separate adapter, maybe change

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        // Setup toolbar
        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbarProfile);
        setSupportActionBar(toolbar);
        getSupportActionBar().setTitle("Profile");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        // Initialize UI
        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileAge = findViewById(R.id.tvProfileAge);
        tvProfileNationalId = findViewById(R.id.tvProfileNationalId);
        rvProfileDataEntries = findViewById(R.id.rvProfileDataEntries);

        rvProfileDataEntries.setLayoutManager(new LinearLayoutManager(this));
        // Optionally create a separate adapter just for DataEntry items,
        // but to keep it short, re-use SearchAdapter in "data-entry only" mode:
        dataEntryAdapter = new SearchAdapter(this);
        rvProfileDataEntries.setAdapter(dataEntryAdapter);

        // Get the profileId from extras
        String profileId = getIntent().getStringExtra("PROFILE_ID");
        if (profileId != null) {
            loadProfileData(profileId);
        }
    }

    private void loadProfileData(String profileId) {
        MockData repo = MockData.getInstance();
        Profile profile = repo.getProfileById(profileId);
        if (profile != null) {
            tvProfileName.setText(profile.getName());
            tvProfileAge.setText("Age: " + profile.getAge());
            tvProfileNationalId.setText("National ID: " + profile.getNationalId());
            // Add other fields as needed later

            // Load data entries for this user
            List<DataEntry> userEntries = repo.getDataEntriesForProfile(profileId);
            // We can store them in a List<Object> so the same adapter can handle it:
            dataEntryAdapter.setResults((List) userEntries);
        }
    }
}

