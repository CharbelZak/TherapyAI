package com.example.therapyai.search;


import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.example.therapyai.R;
import com.example.therapyai.mockdata.MockData;
import com.example.therapyai.models.DataEntry;
import com.example.therapyai.models.Profile;
import com.example.therapyai.search.ProfileActivity;

public class DataEntryActivity extends AppCompatActivity {

    private TextView tvDataEntryTitle, tvDataEntrySummary, tvDataEntryNotes, tvUserInfoInline, tvGraphPlaceholder;
    private Button btnGoToProfile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_data_entry);

        // Setup toolbar
        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbarDataEntry);
        setSupportActionBar(toolbar);
        getSupportActionBar().setTitle("Data Entry");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        // Init views
        tvDataEntryTitle = findViewById(R.id.tvDataEntryTitle);
        tvDataEntrySummary = findViewById(R.id.tvDataEntrySummary);
        tvDataEntryNotes = findViewById(R.id.tvDataEntryNotes);
        tvUserInfoInline = findViewById(R.id.tvUserInfoInline);
        btnGoToProfile = findViewById(R.id.btnGoToProfile);
        tvGraphPlaceholder = findViewById(R.id.tvGraphPlaceholder);

        // Get data entry ID
        String dataEntryId = getIntent().getStringExtra("DATA_ENTRY_ID");
        if (dataEntryId != null) {
            loadDataEntry(dataEntryId);
        }
    }

    private void loadDataEntry(String dataEntryId) {
        MockData repo = MockData.getInstance();
        final DataEntry dataEntry = repo.getDataEntryById(dataEntryId);
        if (dataEntry != null) {
            tvDataEntryTitle.setText(dataEntry.getTitle());
            tvDataEntrySummary.setText(dataEntry.getSummary());
            tvDataEntryNotes.setText(dataEntry.getNotes());

            // If there's a known user
            if (dataEntry.getProfileId() != null) {
                final Profile p = repo.getProfileById(dataEntry.getProfileId());
                if (p != null) {
                    // Show a button to go to the profile
                    btnGoToProfile.setVisibility(View.VISIBLE);
                    tvUserInfoInline.setVisibility(View.GONE);

                    btnGoToProfile.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            Intent intent = new Intent(DataEntryActivity.this, ProfileActivity.class);
                            intent.putExtra("PROFILE_ID", p.getId());
                            startActivity(intent);
                        }
                    });
                } else {
                    // If the profile was not found for some reason, show inline
                    btnGoToProfile.setVisibility(View.GONE);
                    tvUserInfoInline.setVisibility(View.VISIBLE);
                    tvUserInfoInline.setText("User info not found, but profileId = " + dataEntry.getProfileId());
                }
            } else {
                // No associated user => show inline user info
                btnGoToProfile.setVisibility(View.GONE);
                tvUserInfoInline.setVisibility(View.VISIBLE);
                tvUserInfoInline.setText("(No user is associated with this data entry.)");
            }

            // Graph placeholder is just a text for now.
            // we might want to use a chart library like MPAndroidChart
        }
    }
}

