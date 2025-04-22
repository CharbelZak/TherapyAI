package com.example.therapyai.ui.sessions;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
//import android.view.Menu;
//import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;
import com.example.therapyai.BaseSessionActivity; // Your base activity
import com.example.therapyai.R;
import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.models.CardItem;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.data.repository.RecordingRepository;
import com.example.therapyai.ui.viewmodels.SessionViewModel; // Use SessionViewModel
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.Event;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class SessionHostActivity extends BaseSessionActivity {

    private static final String TAG = "SessionHostActivity";
    public static final String EXTRA_CARD_ITEM = "extra_card_item_session"; // Key for intent

    private SessionViewModel viewModel;
    private NavController navController;
//    private AppBarConfiguration appBarConfiguration;
    private ProgressBar progressBar;
    private boolean sessionHasNotes = false;

    private MaterialButton btnPatientDetails;
    private MaterialButton btnSessionNotes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_session_host);

        // --- Get Initial Data (Selected Card) ---
        CardItem initialCard = null;
        if (getIntent().hasExtra(EXTRA_CARD_ITEM)) {
            initialCard = (CardItem) getIntent().getSerializableExtra(EXTRA_CARD_ITEM);
        }
        if (initialCard == null) {
            handleDataError("Error: No CardItem provided to start session.");
            return;
        }

        // --- Setup ViewModel ---
        viewModel = new ViewModelProvider(this).get(SessionViewModel.class);
        viewModel.setSelectedCard(initialCard);

        // --- Setup Navigation ---
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment_session);
        if (navHostFragment == null) {
            handleDataError("Error: NavHostFragment not found.");
            return;
        }
        navController = navHostFragment.getNavController();
        Bundle startArgs = new Bundle();
        startArgs.putSerializable("selectedCardItem", initialCard);

        if (initialCard != null) {
            Log.i(TAG, "Setting graph with startArgs. CardItem Title: " + initialCard.getTitle());
        } else {
            Log.e(TAG, "Setting graph but initialCard is NULL!"); // This would be bad
        }
        if (startArgs.containsKey("selectedCardItem")) {
            Log.d(TAG,"startArgs Bundle DOES contain key 'selectedCardItem'");
        } else {
            Log.e(TAG,"startArgs Bundle DOES NOT contain key 'selectedCardItem'");
        }

        navController.setGraph(R.navigation.session_nav_graph, startArgs);


        // --- Setup Toolbar ---
        Toolbar toolbar = findViewById(R.id.sessionToolbar);
        btnPatientDetails = toolbar.findViewById(R.id.btnPatientDetails);
        btnSessionNotes = toolbar.findViewById(R.id.btnSessionNotes);
        btnPatientDetails.setOnClickListener(v -> showPatientDetailsDialog());
        btnSessionNotes.setOnClickListener(v -> showSessionNotesDialog());


        // --- Listen for Destination Changes to Update Toolbar ---
        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            Log.d(TAG, "Destination Changed to: " + destination.getLabel());
            updateToolbarForDestination(destination);
        });

        // --- Other Views ---
        progressBar = findViewById(R.id.activityProgressBar_session);

        // --- Observe ViewModel ---
        setupViewModelObservers();

        // --- Handle Back Press ---
        setupBackPressHandler();


    }

    private void setupViewModelObservers() {
        // Observe Submit event
        viewModel.triggerSubmit.observe(this, new Event.EventObserver<>(unit -> {
            Log.d(TAG, "Submit event observed in Activity.");
            uploadDataBasedOnSessionType();
        }));

        // Observe Delete event
        viewModel.triggerDelete.observe(this, new Event.EventObserver<>(unit -> {
            Log.d(TAG, "Delete event observed in Activity.");
            showDeleteConfirmationDialog();
        }));

        // Observe Loading state
        viewModel.isLoading.observe(this, isLoading -> {
            if (progressBar != null) {
                progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            }
        });


        viewModel.selectedCard.observe(this, cardItem -> {
            Log.d(TAG,"Selected Card Observer Triggered");
            boolean hasNotes = cardItem != null && cardItem.getSessionNotes() != null && !cardItem.getSessionNotes().trim().isEmpty();
            Log.d(TAG,"Card has notes: " + hasNotes);

            // Update Notes button visibility, respecting the current destination
            updateNotesButtonVisibility(hasNotes);
        });
    }

    private void updateToolbarForDestination(@NonNull NavDestination destination) {
        int destinationId = destination.getId();
        boolean showLeftButtons = (destinationId != R.id.formFragment);

        if (btnPatientDetails != null) {
            btnPatientDetails.setVisibility(showLeftButtons ? View.VISIBLE : View.GONE);
            Log.d(TAG, "Setting Patient Details Button visibility: " + (showLeftButtons ? "VISIBLE" : "GONE"));
        }

        if (btnSessionNotes != null) {
            CardItem card = viewModel.selectedCard.getValue();
            boolean hasNotes = card != null && card.getSessionNotes() != null && !card.getSessionNotes().trim().isEmpty();
            btnSessionNotes.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
            Log.d(TAG, "Setting Notes Button visibility (Destination Check): " + (hasNotes ? "VISIBLE" : "GONE"));
        }
    }

    private void updateNotesButtonVisibility(boolean hasNotes) {
        if (btnSessionNotes != null) {
            btnSessionNotes.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
            Log.d(TAG, "Setting Notes Button visibility (Observer Check): " + (hasNotes ? "VISIBLE" : "GONE"));
        } else {
            Log.w(TAG,"Cannot update notes button visibility - button is null.");
        }
    }


    private void showPatientDetailsDialog() {
        String patientInfo = viewModel.patientData.getValue();
        if (patientInfo == null || patientInfo.trim().isEmpty()) {
            Log.w(TAG, "Patient details button clicked, but no data in ViewModel.");
            Toast.makeText(this, "Patient details not available yet.", Toast.LENGTH_SHORT).show();
            return;
        }

        // Simple display of the stored string. Could be parsed for better formatting.
        new AlertDialog.Builder(this)
                .setTitle(R.string.title_patient_details) // Add this string
                .setMessage(patientInfo) // Display the raw string for now
                .setPositiveButton(R.string.button_ok, null)
                .show();
    }

    private void showSessionNotesDialog() {
        CardItem card = viewModel.selectedCard.getValue();
        if (card == null || card.getSessionNotes() == null || card.getSessionNotes().trim().isEmpty()) {
            Log.w(TAG, "showSessionNotesDialog called but no notes found.");
            Toast.makeText(this, "No session notes available.", Toast.LENGTH_SHORT).show();
            return;
        }

        String notes = card.getSessionNotes();

        // Create a simple dialog to display the notes
        new AlertDialog.Builder(this)
                .setTitle("Session Notes")
                .setMessage(notes) // AlertDialog handles basic text display
                .setPositiveButton(R.string.button_ok, null) // Simple dismiss button
                .show();
    }

    private void uploadDataBasedOnSessionType() {
        CardItem card = viewModel.selectedCard.getValue();
        String sessionType = (card != null) ? card.getType() : null;
        List<NoteCard> notesToUpload = viewModel.combinedNotes.getValue();
        String patientInfo = viewModel.patientData.getValue(); // Assume this holds necessary patient context

        if (sessionType == null || notesToUpload == null || patientInfo == null) {
            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_missing_data_upload));
            viewModel.setLoading(false);
            return;
        }

        // Final check for summary presence and content before upload
        Optional<NoteCard> summaryOpt = notesToUpload.stream().filter(n -> "Summary".equals(n.getTitle())).findFirst();
        if (!summaryOpt.isPresent() || summaryOpt.get().getContent().trim().isEmpty()) {
            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_summary_cannot_be_empty_submit));
            viewModel.setLoading(false);
            // TODO: Consider navigating back to AddSummary or showing edit dialog
            return;
        }

        Log.d(TAG, "Starting upload for session type: " + sessionType);
        viewModel.setLoading(true);
        RecordingRepository repository = RecordingRepository.getInstance(); // Use appropriate repository

        // --- BRANCH BASED ON TYPE ---
        switch (sessionType) {
            case "Default Audio":
                String audioPath = viewModel.rawAudioFilePath.getValue();
                if (audioPath == null || !new File(audioPath).exists()) {
                    handleUploadError("Audio file path is missing or invalid."); return;
                }
                repository.uploadRecordingSession(audioPath, notesToUpload, createSubmissionCallback());
                break;

            case "VR":
                String vrPath = viewModel.vrDataPath.getValue();
                String physioPathVR = viewModel.physioDataPath.getValue(); // VR might also have physio
                // TODO: Implement repository method for VR upload
                Log.w(TAG, "VR Upload not implemented yet.");
                handleUploadError("VR Upload not implemented.");
                // repository.uploadVRSession(vrPath, physioPathVR, notesToUpload, createSubmissionCallback());
                break;

            case "Relaxation":
                String physioPathRelax = viewModel.physioDataPath.getValue();
                // TODO: Implement repository method for Relaxation upload
                Log.w(TAG, "Relaxation Upload not implemented yet.");
                handleUploadError("Relaxation Upload not implemented.");
                // repository.uploadRelaxationSession(physioPathRelax, notesToUpload, createSubmissionCallback());
                break;

            default:
                Log.e(TAG, "Unknown session type for upload: " + sessionType);
                handleUploadError("Cannot upload unknown session type.");
                break;
        }
    }

    // Helper to create the callback for different repository calls
    private RecordingRepository.RecordingSubmissionCallback createSubmissionCallback() {
        return new RecordingRepository.RecordingSubmissionCallback() {
            @Override
            public void onSuccess(SessionSubmissionResponse response) {
                runOnUiThread(() -> {
                    viewModel.setLoading(false);
                    Log.d(TAG, "Upload successful: " + response);
                    showSuccessDialog(); // Leads to cleanupAndFinish(false)
                });
            }

            @Override
            public void onFailure(String errorMessage) {
                handleUploadError(errorMessage); // Centralized error handling
            }
        };
    }

    private void handleUploadError(String errorMessage) {
        runOnUiThread(() -> {
            viewModel.setLoading(false);
            Log.e(TAG, "Upload failed: " + errorMessage);
            showErrorDialog(getString(R.string.dialog_title_upload_failed), errorMessage);
        });
    }

    private void setupBackPressHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (Boolean.TRUE.equals(viewModel.isLoading.getValue())) {
                    Toast.makeText(SessionHostActivity.this, R.string.toast_upload_in_progress, Toast.LENGTH_SHORT).show();
                    return; // Prevent back during critical ops
                }

                // Check current destination ID against the start destination ID
                if (navController.getCurrentDestination() != null &&
                        navController.getCurrentDestination().getId() == navController.getGraph().getStartDestinationId()) {
                    // If we are at the start destination (FormFragment), show discard dialog
                    showDiscardConfirmationDialog();
                } else {
                    // If we are NOT at the start destination, ALSO show discard dialog
                    // because the flow is linear and requires confirmation to exit early.
                    showDiscardConfirmationDialog();
                    // If you wanted to allow back navigation between some steps (e.g., Review -> Summary),
                    // you would add more complex logic here, checking specific destinations and potentially
                    // calling navController.navigateUp() or viewModel.navigateBack() before showing the dialog.
                }
            }
        });
    }


    // Reuse dialog methods from SendActivity
    private void showSuccessDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_success)
                .setMessage(R.string.dialog_message_success_upload)
                .setPositiveButton(R.string.button_ok, (dialog, which) -> {
                    cleanupAndFinish(false); // SUCCESS
                })
                .setCancelable(false)
                .show();
    }
    private void showDeleteConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_delete_session)
                .setMessage(R.string.dialog_message_delete_session)
                .setPositiveButton(R.string.button_delete, (dialog, which) -> {
                    cleanupAndFinish(true); // DELETE CONFIRMED
                })
                .setNegativeButton(R.string.button_cancel, (dialog, which) -> {
                    viewModel.setLoading(false); // Reset loading state if cancelled
                })
                .setOnCancelListener(dialog -> {
                    viewModel.setLoading(false); // Also reset if dismissed
                })
                .show();
    }
    private void showErrorDialog(String title, String message) {
        viewModel.setLoading(false);
        String fullMessage = message;
        if (title.equals(getString(R.string.dialog_title_upload_failed))) {
            fullMessage += "\n\n" + getString(R.string.error_check_connection);
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(fullMessage)
                .setPositiveButton(R.string.button_ok, null)
                .show();
    }
    private void showDiscardConfirmationDialog() {
        new AlertDialog.Builder(SessionHostActivity.this)
                .setTitle(R.string.dialog_title_cancel_submission)
                .setMessage(R.string.dialog_message_cancel_submission)
                .setPositiveButton(R.string.button_yes_discard, (dialog, which) -> {
                    cleanupAndFinish(true);
                })
                .setNegativeButton(R.string.button_no_stay, (dialog, which) -> {

                    viewModel.setLoading(false);
                    Log.d(TAG, "User chose to stay, ensuring loading state is false.");
                })
                .setOnCancelListener(dialog -> {
                    viewModel.setLoading(false);
                    Log.d(TAG, "Discard dialog dismissed, ensuring loading state is false.");
                })
                .show();
    }

    private void cleanupAndFinish(boolean isDeletion) {
        Log.d(TAG, "Cleanup and Finish called. Is Deletion: " + isDeletion);

        // Delete relevant files based on session type
        CardItem card = viewModel.selectedCard.getValue();
        String sessionType = (card != null) ? card.getType() : "Unknown";

        List<String> pathsToDelete = new ArrayList<>();
        pathsToDelete.add(viewModel.rawAudioFilePath.getValue());
        pathsToDelete.add(viewModel.vrDataPath.getValue());
        pathsToDelete.add(viewModel.physioDataPath.getValue());

        for (String filePath : pathsToDelete) {
            if (filePath != null) {
                File file = new File(filePath);
                if (file.exists()) {
                    Log.d(TAG, "Deleting file: " + file.getAbsolutePath() + " for sessionType: " + sessionType);
                    AESUtil.secureDelete(file); // Consider running in background if slow
                } else {
                    Log.w(TAG, "File path provided but file not found for deletion: " + filePath);
                }
            }
        }

        // Log audit event
        if (isDeletion) {
            logAuditEvent("SESSION_DISCARDED", "User discarded session (Type: " + sessionType + ").");
        } else {
            logAuditEvent("SESSION_SUBMITTED", "User submitted session successfully (Type: " + sessionType + ").");
        }

        finish(); // Close the activity
    }


    private void logAuditEvent(String eventType, String details) { /* ... same as before ... */
        Log.i("AUDIT_EVENT", eventType + ": " + details + " (User: " + EphemeralPrefs.getInstance().getUserId() + ")");
    }
    private void handleDataError(String errorMessage) {
        Log.e(TAG, errorMessage);
        Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
        finish();
    }

//    // --- Handle Toolbar Navigation ---
//    @Override
//    public boolean onSupportNavigateUp() {
//        // Let NavController handle Up navigation, otherwise default behavior
//        return NavigationUI.navigateUp(navController, appBarConfiguration)
//                || super.onSupportNavigateUp();
//
//    }
}