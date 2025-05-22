package com.example.therapyai.ui.sessions.session;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;

import com.example.therapyai.BaseSessionActivity;
import com.example.therapyai.R;
import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.local.models.CardItem;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.data.repository.RecordingRepository;
import com.example.therapyai.ui.viewmodels.SessionViewModel;
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.Event;
import com.google.android.material.button.MaterialButton;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class SessionHostActivity extends BaseSessionActivity {

    private static final String TAG = "SessionHostActivity";
    public static final String EXTRA_CARD_ITEM = "extra_card_item_session";
    private static final int REQUEST_CODE_CONFIRM_DEVICE_CREDENTIALS = 123;
    private SessionViewModel.AuthReason pendingAuthReason = null;

    private SessionViewModel viewModel;
    private NavController navController;
    private ProgressBar progressBar;
    private boolean sessionHasNotes = false;

    private MaterialButton btnPatientDetails;
    private MaterialButton btnSessionNotes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_session_host);

        CardItem initialCard = null;
        if (getIntent().hasExtra(EXTRA_CARD_ITEM)) {
            initialCard = (CardItem) getIntent().getSerializableExtra(EXTRA_CARD_ITEM);
        }
        if (initialCard == null) {
            handleDataError("Error: No CardItem provided to start session.");
            return;
        }

        viewModel = new ViewModelProvider(this).get(SessionViewModel.class);
        viewModel.setSelectedCard(initialCard);
        setupViewModelObservers();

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


        Toolbar toolbar = findViewById(R.id.sessionToolbar);
        btnPatientDetails = toolbar.findViewById(R.id.btnPatientDetails);
        btnSessionNotes = toolbar.findViewById(R.id.btnSessionNotes);
        btnPatientDetails.setOnClickListener(v -> showPatientDetailsDialog());
        btnSessionNotes.setOnClickListener(v -> showSessionNotesDialog());


        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            Log.d(TAG, "Destination Changed to: " + destination.getLabel());
            updateToolbarForDestination(destination);
        });

        progressBar = findViewById(R.id.activityProgressBar_session);

//        setupViewModelObservers();

        setupBackPressHandler();


    }

    private void setupViewModelObservers() {
        viewModel.selectedCard.observe(this, cardItem -> {
            Log.d(TAG,"Selected Card Observer Triggered");
            boolean hasNotes = cardItem != null && cardItem.getSessionNotes() != null && !cardItem.getSessionNotes().trim().isEmpty();
            Log.d(TAG,"Card has notes: " + hasNotes);

            updateNotesButtonVisibility(hasNotes);
        });

        viewModel.userAuthRequired.observe(this, new Event.EventObserver<>(authReason -> {
            Log.i(TAG, "User authentication required for: " + authReason);
            pendingAuthReason = authReason; // Store why we need auth
            KeyguardManager keyguardManager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (keyguardManager != null && keyguardManager.isKeyguardSecure()) {
                Intent intent = keyguardManager.createConfirmDeviceCredentialIntent(
                        getString(R.string.auth_dialog_title), // "Unlock to continue"
                        getString(R.string.auth_dialog_description) // "TherapyAI needs you to confirm your screen lock to secure this session."
                );
                if (intent != null) {
                    try {
                        startActivityForResult(intent, REQUEST_CODE_CONFIRM_DEVICE_CREDENTIALS);
                    } catch (Exception e) {
                        Log.e(TAG, "Could not launch confirm device credential intent", e);
                        Toast.makeText(this, R.string.error_launching_auth, Toast.LENGTH_LONG).show();
                        pendingAuthReason = null; // Clear reason if can't launch
                    }
                } else {
                    Log.w(TAG, "Device is secure, but createConfirmDeviceCredentialIntent returned null. Keyguard might not be set up with a PIN/Pattern/Password.");
                    Toast.makeText(this,R.string.error_auth_not_configurable, Toast.LENGTH_LONG).show();
                    pendingAuthReason = null;
                }
            } else {
                Log.w(TAG, "Keyguard is not secure. Cannot enforce biometric/PIN auth for key.");
                Toast.makeText(this, R.string.error_device_not_secure, Toast.LENGTH_LONG).show(); // security risk, being treated as a failure, app demenand auth on login.
                pendingAuthReason = null; // Clear reason
                // Potentially call a "handleAuthFailed" method, maybe later implementation.
            }
        }));

        viewModel.errorMessage.observe(this, new Event.EventObserver<>(message -> {
            Log.w(TAG, "Displaying error message: " + message);
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }));

        viewModel.isLoading.observe(this, isLoading -> {
            if (progressBar != null) {
                progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            }
            // Disable/Enable UI elements based on loading state if necessary
        });

        viewModel.selectedCard.observe(this, cardItem -> {
            Log.d(TAG,"Selected Card Observer Triggered in Activity");
            boolean hasNotes = cardItem != null && cardItem.getSessionNotes() != null && !cardItem.getSessionNotes().trim().isEmpty();
            updateNotesButtonVisibility(hasNotes);
            // might also need to update the toolbar title here if it depends on the card
        });

        viewModel.triggerSubmit.observe(this, new Event.EventObserver<>(unit -> {
            Log.d(TAG, "Submit event observed in Activity. ViewModel isLoading: " + viewModel.isLoading.getValue());
            uploadDataBasedOnSessionType();
        }));

        viewModel.triggerDelete.observe(this, new Event.EventObserver<>(unit -> {
            Log.d(TAG, "Delete event observed in Activity. ViewModel isLoading: " + viewModel.isLoading.getValue());
            showDeleteConfirmationDialog();
        }));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_CONFIRM_DEVICE_CREDENTIALS) {
            if (resultCode == RESULT_OK) {
                Log.i(TAG, "Device credentials confirmed successfully.");
                // Retry the action that required authentication
                if (pendingAuthReason != null) {
                    Log.d(TAG, "Retrying action for: " + pendingAuthReason);
                    if (pendingAuthReason == SessionViewModel.AuthReason.START_RECORDING) {
                        // To retry starting recording, you might need to navigate back to
                        // AudioRecordFragment or have a method in AudioRecordFragment to call.
                        // For simplicity here, assume AudioRecordFragment can be told to retry
                        // or the user will press "Start" again.
                        // A more robust way is for AudioRecordFragment to observe an "auth_successful_for_start" event.
                        Toast.makeText(this, R.string.toast_auth_success_try_again, Toast.LENGTH_SHORT).show();

                    } else if (pendingAuthReason == SessionViewModel.AuthReason.SUBMIT_SESSION) {
                        viewModel.setLoading(true); // Set loading before retrying submit
                        uploadDataBasedOnSessionType();
                    }
                }
            } else {
                Log.w(TAG, "Device credentials confirmation failed or was cancelled.");
                Toast.makeText(this, R.string.toast_auth_failed, Toast.LENGTH_LONG).show();
                // Handle failed authentication (e.g., user can't proceed with the action)
                // Ensure loading state is reset if it was set.
                viewModel.setLoading(false);
            }
            pendingAuthReason = null; // Clear the pending reason
        }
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

        new AlertDialog.Builder(this)
                .setTitle(R.string.title_patient_details)
                .setMessage(patientInfo)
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
        CardItem card = viewModel.getSelectedCardValue();
        String sessionType = (card != null) ? card.getType() : null;
        List<NoteCard> notesToUpload = viewModel.combinedNotes.getValue();
        String patientInfo = viewModel.patientData.getValue();
        String therapistInfo = SessionManager.getInstance().getTherapistDetails();

        String encryptedAudioPath = viewModel.encryptedAudioFilePath.getValue();
        String encryptedDekBase64 = viewModel.encryptedDataEncryptionKey.getValue(); // Get DEK

        if (sessionType == null || notesToUpload == null || patientInfo == null || therapistInfo == null) {
            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_missing_data_upload));
            viewModel.setLoading(false);
            return;
        }

        Optional<NoteCard> summaryOpt = notesToUpload.stream().filter(n -> "Summary".equals(n.getTitle())).findFirst();
        if (!summaryOpt.isPresent() || summaryOpt.get().getContent().trim().isEmpty()) {
            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_summary_cannot_be_empty_submit));
            viewModel.setLoading(false);
            return;
        }

        Log.d(TAG, "Starting upload for session type: " + sessionType);

        RecordingRepository repository = RecordingRepository.getInstance();

        switch (sessionType) {
            case "Default Audio":
                if (encryptedAudioPath == null || !new File(encryptedAudioPath).exists()) {
                    handleUploadError("Encrypted audio file path is missing or invalid.");
                    return;
                }
                if (encryptedDekBase64 == null || encryptedDekBase64.isEmpty()) { // Check for DEK
                    handleUploadError("Session encryption key (DEK) is missing.");
                    return;
                }
                repository.uploadRecordingSession(encryptedAudioPath,
                        encryptedDekBase64, // Pass DEK
                        patientInfo,
                        therapistInfo,
                        notesToUpload,
                        createSubmissionCallback());
                break;
            // ... other cases ...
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
                    Log.d(TAG, "Upload successful: " + response.getMessage());
                    showSuccessDialog();
                });
            }

            @Override
            public void onFailure(String errorMessage) {
                final String lowerErrorMessage = errorMessage != null ? errorMessage.toLowerCase() : "";
                // Check for specific phrases/exceptions indicating key authentication issues
                if (lowerErrorMessage.contains("key authentication required") ||
                        lowerErrorMessage.contains("javax.crypto.aeadbadtagexception") || // Specifically check for AEADBadTagException
                        lowerErrorMessage.contains("user not authenticated") || // General check for UserNotAuthenticatedException
                        lowerErrorMessage.contains("keystoreoperation") && lowerErrorMessage.contains("finish failed") // Broader check for Keystore finish errors
                ) {
                    runOnUiThread(() -> {
                        Log.w(TAG, "Upload failed due to potential key/Keystore authentication issue: " + errorMessage);
                        viewModel.requestUserAuthentication(SessionViewModel.AuthReason.SUBMIT_SESSION);
                    });
                } else {
                    // For other errors, handle them as generic upload failures.
                    handleUploadError(errorMessage);
                }
            }
        };
    }

    private void handleUploadError(String errorMessage) {
        runOnUiThread(() -> {
            if (Boolean.TRUE.equals(viewModel.isLoading.getValue())) {
                viewModel.setLoading(false);
            }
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
                if (navController.getCurrentDestination() != null &&
                        navController.getCurrentDestination().getId() == navController.getGraph().getStartDestinationId()) {
                    showDiscardConfirmationDialog();
                } else {
                    showDiscardConfirmationDialog();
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

        viewModel.clearSensitiveSessionData();

        List<String> pathsToDelete = new ArrayList<>();

        if (viewModel.encryptedAudioFilePath.getValue() != null) { // Use the correct LiveData getter
            pathsToDelete.add(viewModel.encryptedAudioFilePath.getValue());
        }

        // TODO: more paths depending on the session...


        for (String filePath : pathsToDelete) {
            if (filePath != null) {
                File file = new File(filePath);
                if (file.exists()) {
                    Log.d(TAG, "Securely deleting file in SessionHostActivity.cleanupAndFinish: " + file.getAbsolutePath());
                    AESUtil.secureDelete(file);
                } else {
                    Log.w(TAG, "File path provided for deletion but file not found: " + filePath);
                }
            }
        }

        if (isDeletion) {
            logAuditEvent("SESSION_DISCARDED", "User discarded session (Type: " + sessionType + ").");
        } else {

            logAuditEvent("SESSION_SUBMITTED_OR_COMPLETED_LOCALLY", "Session flow completed in activity (Type: " + sessionType + "). Actual submission state tracked by repo.");
        }
        finish();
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