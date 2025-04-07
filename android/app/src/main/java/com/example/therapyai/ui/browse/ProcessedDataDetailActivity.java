package com.example.therapyai.ui.browse;

import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog; // Import AlertDialog
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.therapyai.R;
import com.example.therapyai.data.remote.models.SessionTranscript;
import com.example.therapyai.data.repository.ProcessedDataRepository;
import com.example.therapyai.ui.adapters.TranscriptAdapter;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class ProcessedDataDetailActivity extends AppCompatActivity {

    private String dataId;
    private ProcessedDataRepository repository;
    private ProgressBar progressBar;
    private RecyclerView transcriptRecyclerView;
    private TranscriptAdapter transcriptAdapter;
    private Button btnSendRevised;
    private List<SessionTranscript> transcriptData = new ArrayList<>();
    private Gson gson = new Gson();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_processed_data_detail);

        dataId = getIntent().getStringExtra("data_id");
        if (dataId == null) {
            Toast.makeText(this, "Invalid data ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Init Views
        progressBar = findViewById(R.id.progressBar);
        transcriptRecyclerView = findViewById(R.id.transcriptRecyclerView);
        btnSendRevised = findViewById(R.id.btnSendRevised);
        Toolbar toolbar = findViewById(R.id.toolbar);

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Review Transcript");
        }

        repository = ProcessedDataRepository.getInstance();


        transcriptAdapter = new TranscriptAdapter(transcriptData, this);
        transcriptRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        transcriptRecyclerView.setAdapter(transcriptAdapter);

        loadTranscriptData();

        btnSendRevised.setOnClickListener(v -> sendRevisedData());

        OnBackPressedCallback callback = new OnBackPressedCallback(true /* enabled by default */) {
            @Override
            public void handleOnBackPressed() {
                // Check for changes using the adapter's method
                if (transcriptAdapter.hasChanges()) {
                    new AlertDialog.Builder(ProcessedDataDetailActivity.this)
                            .setTitle("Unsaved Changes")
                            .setMessage("Discard edits and go back?")
                            .setPositiveButton("Discard", (dialog, which) -> {
                                // If confirmed, disable this callback and let the default back press happen
                                setEnabled(false); // Disable this callback
                                ProcessedDataDetailActivity.this.getOnBackPressedDispatcher().onBackPressed(); // Trigger default behavior
                                // finish(); // Alternatively, just call finish():
                            })
                            .setNegativeButton("Cancel", (dialog, which) -> {
                                // Do nothing, stay on the screen
                            })
                            .show();
                } else {
                    // No changes, disable this callback and let the default back press happen
                    setEnabled(false); // Disable this callback
                    ProcessedDataDetailActivity.this.getOnBackPressedDispatcher().onBackPressed(); // Trigger default behavior
                    // finish(); // Alternatively, just call finish():
                }
            }
        };
        // Add the callback to the dispatcher
        getOnBackPressedDispatcher().addCallback(this, callback);


        loadTranscriptData();
        btnSendRevised.setOnClickListener(v -> sendRevisedData());

    }

    private void loadTranscriptData() {
        progressBar.setVisibility(View.VISIBLE);
        repository.getSessionTranscript(dataId, new ProcessedDataRepository.TranscriptCallback() {
            @Override
            public void onTranscriptLoaded(String transcriptJson) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    try {
                        Type listType = new TypeToken<ArrayList<SessionTranscript>>(){}.getType();
                        List<SessionTranscript> loadedData = gson.fromJson(transcriptJson, listType);
                        // Use adapter's update method
                        transcriptAdapter.updateData(loadedData != null ? loadedData : new ArrayList<>());
                    } catch (Exception e) {
                        transcriptAdapter.updateData(new ArrayList<>()); // Clear data on error
                        Toast.makeText(ProcessedDataDetailActivity.this, "Error parsing transcript.", Toast.LENGTH_SHORT).show();
                        Log.e("ProcessedDataDetail", "JSON Parsing error", e);
                    }
                });
            }

            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(ProcessedDataDetailActivity.this, "Error loading transcript: " + errorMessage, Toast.LENGTH_SHORT).show();
                    // Maybe finish or show retry option
                });
            }
        });
    }

    private void sendRevisedData() {
        progressBar.setVisibility(View.VISIBLE);
        btnSendRevised.setEnabled(false);

        // Get final data (adapter should have updated the list)
        String revisedTranscriptJson = gson.toJson(transcriptAdapter.getCurrentData());


        repository.submitFinalTranscript(dataId, revisedTranscriptJson, new ProcessedDataRepository.OperationCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(ProcessedDataDetailActivity.this, "Transcript submitted successfully!", Toast.LENGTH_SHORT).show();
                    // Server handles removing from pending. Client just finishes.
                    finish(); // Go back to the (now refreshed) inbox
                });
            }

            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    btnSendRevised.setEnabled(true); // Re-enable button on error
                    Toast.makeText(ProcessedDataDetailActivity.this, "Error submitting transcript: " + errorMessage, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            handleBackPress(); // Use custom back press handler
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void handleBackPress() {
        if (transcriptAdapter.hasChanges()) { // Check adapter flag
            new AlertDialog.Builder(this)
                    .setTitle("Unsaved Changes")
                    .setMessage("Discard edits and go back?")
                    .setPositiveButton("Discard", (dialog, which) -> finish()) // Use finish() to go back
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            finish(); // No changes, just go back
        }
    }


}