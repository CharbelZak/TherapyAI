package com.example.therapyai.ui.sessions.defaultAudio;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.RecordingData;

import java.io.File;

public class SummaryActivity extends AppCompatActivity {
    private String audioFilePath;
    private String previousNotes;
    private EditText notesEditText;
    private EditText summaryEditText;
    private Button submitButton;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_summary);

        // Get data from intent
        audioFilePath = getIntent().getStringExtra("audioFilePath");
        previousNotes = getIntent().getStringExtra("notes");

        // Initialize views
        initializeViews();

        // Set up the previous notes
        notesEditText.setText(previousNotes);

        // Set up submit button
        setupSubmitButton();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                new AlertDialog.Builder(SummaryActivity.this)
                        .setTitle("Cancel Recording")
                        .setMessage("Are you sure you want to cancel? All recording data will be lost.")
                        .setPositiveButton("Yes", (dialog, which) -> {
                            cleanupAndFinish();
                        })
                        .setNegativeButton("No", null)
                        .show();

            }
        });
    }

    private void initializeViews() {
        notesEditText = findViewById(R.id.notesEditText);
        summaryEditText = findViewById(R.id.summaryEditText);
        submitButton = findViewById(R.id.submitButton);
        progressBar = findViewById(R.id.progressBar);
    }

    private void setupSubmitButton() {
        submitButton.setOnClickListener(v -> {
            showSubmitConfirmationDialog();
        });
    }

    private void showSubmitConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Submit Recording")
                .setMessage("Are you sure you want to submit? This will upload all data and remove it from the device.")
                .setPositiveButton("Yes", (dialog, which) -> {
                    uploadData();
                })
                .setNegativeButton("No", null)
                .show();
    }

    private void uploadData() {
        // Show progress
        progressBar.setVisibility(View.VISIBLE);
        submitButton.setEnabled(false);

        // Create data object
        RecordingData data = new RecordingData(
                audioFilePath,
                notesEditText.getText().toString(),
                summaryEditText.getText().toString()
        );

        // Simulated upload - replace with actual upload logic
        new Thread(() -> {
            // Simulate network delay
            try {
                Thread.sleep(2000);

                // Upload successful
                runOnUiThread(() -> {
                    cleanupAndFinish();
                });
            } catch (InterruptedException e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    showErrorDialog();
                    progressBar.setVisibility(View.GONE);
                    submitButton.setEnabled(true);
                });
            }
        }).start();
    }

    private void showErrorDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Error")
                .setMessage("Failed to upload recording. Please try again.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void cleanupAndFinish() {
        // Delete the recording file
        File file = new File(audioFilePath);
        if (file.exists()) {
            file.delete();
        }

        // Clear all data and finish
        finish();
    }

}