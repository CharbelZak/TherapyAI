package com.example.therapyai.ui.sessions.defaultAudio;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.local.models.RecordingData;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.data.repository.RecordingRepository;
import com.example.therapyai.ui.adapters.NoteCardAdapter;
import com.example.therapyai.utils.AESUtil;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;


public class SendActivity extends AppCompatActivity {

    private static final String TAG = "SendActivity";

    private RecordingData recordingData; // Holds file path and notes
    private ArrayList<NoteCard> noteCards = new ArrayList<>(); // Local copy for adapter
    private RecyclerView cardRecyclerView;
    private NoteCardAdapter noteCardAdapter;
    private MaterialButton btnAddSummary;
    private MaterialButton btnDeleteSession;
    private MaterialButton btnSendSession;
    private ProgressBar progressBar;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_send);

        // --- Receive Data ---
        if (getIntent().hasExtra("recordingData")) {
            recordingData = (RecordingData) getIntent().getSerializableExtra("recordingData");
            if (recordingData != null && recordingData.getRawAudioFilePath() != null) {
                // audioFilePath = recordingData.getRawAudioFilePath(); // Store path locally if needed often
                if (recordingData.getNoteCards() != null) {
                    noteCards.addAll(recordingData.getNoteCards()); // Populate local list for adapter
                }
                Log.d(TAG, "Received RecordingData. File: " + recordingData.getRawAudioFilePath() + ", Notes: " + noteCards.size());
            } else {
                handleDataError("Error: Invalid recording data received.");
                return;
            }
        } else {
            handleDataError("Error: No recording data provided.");
            return;
        }

        // Initialize views
        initializeViews();
        setupRecyclerView();
        setupButtonListeners();
        setupBackPressHandler();
    }

    private void handleDataError(String errorMessage) {
        Log.e(TAG, errorMessage);
        Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
        // Cannot proceed without data, finish activity
        finish();
    }

    private void initializeViews() {
        cardRecyclerView = findViewById(R.id.cardRecyclerView);
        btnAddSummary = findViewById(R.id.btnAddSummary);
        btnDeleteSession = findViewById(R.id.btnDeleteSession);
        btnSendSession = findViewById(R.id.btnSendSession);
        progressBar = findViewById(R.id.progressBar);
    }

    private void setupRecyclerView() {
        // Use the same adapter, passing the edit handler
        noteCardAdapter = new NoteCardAdapter(noteCards, this::showEditNoteDialog);
        cardRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        cardRecyclerView.setAdapter(noteCardAdapter);
    }

    // --- Button Listeners ---
    private void setupButtonListeners() {
        btnAddSummary.setOnClickListener(v -> handleAddOrEditSummary());
        btnDeleteSession.setOnClickListener(v -> showDeleteConfirmationDialog());
        btnSendSession.setOnClickListener(v -> showSubmitConfirmationDialog());
    }

    private void handleAddOrEditSummary() {
        Optional<NoteCard> existingSummary = noteCards.stream()
                .filter(card -> "Summary".equals(card.getTitle()))
                .findFirst();

        if (existingSummary.isPresent()) {
            showEditNoteDialog(existingSummary.get()); // Edit existing summary
        } else {
            showAddNoteDialog(true); // Add a new summary note
        }
    }

    // --- Note Dialogs (Add/Edit - Reuse logic from AudioRecordActivity, simplified) ---

    private void showAddNoteDialog(boolean isSummary) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        // Hide timestamp checkbox in SendActivity
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);

        String dialogTitle = isSummary ? getString(R.string.dialog_title_add_summary) : getString(R.string.dialog_title_add_note);

        new AlertDialog.Builder(this)
                .setTitle(dialogTitle)
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                        String title = isSummary ? "Summary" : getString(R.string.note_title_generic, noteCards.size() + 1);
                        // Add note with a unique index (use current size)
                        noteCards.add(new NoteCard(title, "", noteText, noteCards.size())); // No timestamp here
                        noteCardAdapter.notifyItemInserted(noteCards.size() - 1);
                        cardRecyclerView.scrollToPosition(noteCards.size() - 1);
                    }
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    private void showEditNoteDialog(NoteCard noteCardToEdit) {
        // Find current adapter position by matching the object itself or its original index
        int currentAdapterPosition = noteCards.indexOf(noteCardToEdit);
        if (currentAdapterPosition == -1) {
            Log.e(TAG, "Could not find note to edit in current list.");
            Toast.makeText(this, "Error finding note.", Toast.LENGTH_SHORT).show();
            return;
        }
        final int adapterPos = currentAdapterPosition;

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);
        etNote.setText(noteCardToEdit.getContent());

        String dialogTitle = getString(R.string.dialog_title_edit_note) + " (" + noteCardToEdit.getTitle() + ")";
        // Special handling if it's the Summary note
        boolean isSummary = "Summary".equals(noteCardToEdit.getTitle());

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(dialogTitle)
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
                    String updatedNoteText = etNote.getText().toString().trim();
                    if (!updatedNoteText.isEmpty() && !updatedNoteText.equals(noteCardToEdit.getContent())) {
                        noteCardToEdit.setContent(updatedNoteText);
                        noteCards.set(adapterPos, noteCardToEdit);
                        noteCardAdapter.notifyItemChanged(adapterPos);
                    }
                })
                .setNegativeButton(R.string.button_cancel, null);

        // Only allow deleting non-summary notes easily, or prompt differently for summary?
        // For now, allow deleting any note via edit dialog
        builder.setNeutralButton(R.string.button_delete, (dialogInterface, i) -> {
            noteCards.remove(adapterPos);
            // Update original indices if necessary (less critical here than in RecordActivity)
            for (int j = adapterPos; j < noteCards.size(); j++) {
                noteCards.get(j).setIndex(noteCards.get(j).getIndex() -1);
            }
            noteCardAdapter.notifyItemRemoved(adapterPos);
            noteCardAdapter.notifyItemRangeChanged(adapterPos, noteCards.size() - adapterPos);
        });

        builder.show();
    }


    // --- Confirmation Dialogs ---

    private void showDeleteConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_delete_session)
                .setMessage(R.string.dialog_message_delete_session)
                .setPositiveButton(R.string.button_delete, (dialog, which) -> {
                    cleanupAndFinish(true); // Delete confirmed
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    private void showSubmitConfirmationDialog() {
        // Optional: Check if summary exists and warn if not?
        boolean summaryExists = noteCards.stream().anyMatch(card -> "Summary".equals(card.getTitle()));
        String message = getString(R.string.dialog_message_submit_session);
        if (!summaryExists) {
            message += "\n\n" + getString(R.string.warning_no_summary);
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_submit_session)
                .setMessage(message)
                .setPositiveButton(R.string.button_submit, (dialog, which) -> {
                    uploadData();
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }


    // --- Upload and Cleanup ---

    private void uploadData() {
        if (recordingData == null || recordingData.getRawAudioFilePath() == null) {
            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_missing_data_upload));
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        setButtonsEnabled(false); // Disable buttons during upload

        // Pass the updated noteCards list (including potential summary)
        // The repository will handle extracting summary vs notes for metadata
        RecordingRepository repository = RecordingRepository.getInstance();
        repository.uploadRecordingSession(
                recordingData.getRawAudioFilePath(), // Pass just the path
                noteCards,                       // Pass the current list of NoteCards
                new RecordingRepository.RecordingSubmissionCallback() {
                    @Override
                    public void onSuccess(SessionSubmissionResponse response) {
                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            // Don't re-enable buttons on success, show dialog then finish
                            Log.d(TAG, "Upload successful: " + response); // Log response if needed
                            showSuccessDialog();
                        });
                    }

                    @Override
                    public void onFailure(String errorMessage) {
                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            setButtonsEnabled(true); // Re-enable buttons on failure
                            Log.e(TAG, "Upload failed: " + errorMessage);
                            showErrorDialog(getString(R.string.dialog_title_upload_failed), errorMessage);
                        });
                    }
                });
    }

    private void setButtonsEnabled(boolean enabled) {
        btnAddSummary.setEnabled(enabled);
        btnDeleteSession.setEnabled(enabled);
        btnSendSession.setEnabled(enabled);
        // Disable interaction with RecyclerView during upload? Optional.
        cardRecyclerView.setEnabled(enabled);
    }

    private void showSuccessDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_success)
                .setMessage(R.string.dialog_message_success_upload)
                .setPositiveButton(R.string.button_ok, (dialog, which) -> {
                    cleanupAndFinish(false); // Success, don't treat as deletion
                })
                .setCancelable(false)
                .show();
    }

    private void showErrorDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message + "\n\n" + getString(R.string.error_check_connection))
                .setPositiveButton(R.string.button_ok, null)
                .show();
    }

    // --- Back Press and Cleanup ---

    private void setupBackPressHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Always confirm leaving this screen, as it implies discarding the session
                new AlertDialog.Builder(SendActivity.this)
                        .setTitle(R.string.dialog_title_cancel_submission)
                        .setMessage(R.string.dialog_message_cancel_submission)
                        .setPositiveButton(R.string.button_yes_discard, (dialog, which) -> {
                            cleanupAndFinish(true); // Discard session
                            setEnabled(false); // Disable callback
                            handleOnBackPressed(); // Default back behavior
                        })
                        .setNegativeButton(R.string.button_no_stay, null)
                        .show();
            }
        });
    }

    /**
     * Cleans up temporary files and finishes the activity.
     * @param isDeletion True if this is called due to explicit deletion or cancellation.
     */
    private void cleanupAndFinish(boolean isDeletion) {
        Log.d(TAG, "Cleanup and Finish called. Is Deletion: " + isDeletion);
        // CRITICAL: Delete the raw audio file received from AudioRecordActivity
        if (recordingData != null && recordingData.getRawAudioFilePath() != null) {
            File rawFile = new File(recordingData.getRawAudioFilePath());
            if (rawFile.exists()) {
                Log.d(TAG, "Deleting raw audio file: " + rawFile.getAbsolutePath());
                AESUtil.secureDelete(rawFile); // Use secure delete
                // rawFile.delete(); // Use simple delete if secureDelete causes issues
            } else {
                Log.w(TAG, "Raw audio file not found for deletion: " + recordingData.getRawAudioFilePath());
            }
        } else {
            Log.w(TAG, "RecordingData or file path was null during cleanup.");
        }

        // Clear local data references
        noteCards.clear();
        recordingData = null;

        // If it was a successful submission or explicit deletion, log audit event (placeholder)
        if (isDeletion) {
            logAuditEvent("SESSION_DISCARDED", "User discarded session from SendActivity.");
        } else {
            logAuditEvent("SESSION_SUBMITTED_OR_CLOSED", "User closed SendActivity after potential submission.");
        }

        finish(); // Close the activity
    }

    // Placeholder for audit logging
    private void logAuditEvent(String eventType, String details) {
        Log.i("AUDIT_EVENT", eventType + ": " + details + " (User: " + EphemeralPrefs.getInstance().getUserId() + ")");
        // In real app, send this to a secure logging endpoint
    }
}
//
//public class SendActivity extends AppCompatActivity {
//    private String audioFilePath;
//    private List<NoteCard> noteCards = new ArrayList<>();
//    private RecyclerView cardRecyclerView;
//    private NoteCardAdapter noteCardAdapter;
//    private MaterialButton btnAddSummary;
//    private MaterialButton btnDeleteSession;
//    private MaterialButton btnSendSession;
//    private ProgressBar progressBar;
//
//    @Override
//    protected void onCreate(Bundle savedInstanceState) {
//        super.onCreate(savedInstanceState);
//        setContentView(R.layout.activity_send);
//
//        audioFilePath = getIntent().getStringExtra("audioFilePath");
//
//        if (getIntent().hasExtra("notes")) {
////            Toast.makeText(this, "Note cards exist", Toast.LENGTH_SHORT).show();
//            ArrayList<NoteCard> receivedNoteCards =
//                    (ArrayList<NoteCard>) getIntent().getSerializableExtra("notes");
//            if (receivedNoteCards != null && !receivedNoteCards.isEmpty()) {
////                Toast.makeText(this, "Note cards exist and are not empty", Toast.LENGTH_SHORT).show();
//                noteCards.addAll(receivedNoteCards);
//            }
//        }
//
//        // Initialize views
//        initializeViews();
//
//        // Setup recycler view
//        setupRecyclerView();
//
//
//        // Set up button listeners
//        setupButtonListeners();
//
//        // Handle back button press
//        setupBackPressHandler();
//    }
//
//    private void initializeViews() {
//        cardRecyclerView = findViewById(R.id.cardRecyclerView);
//        btnAddSummary = findViewById(R.id.btnAddSummary);
//        btnDeleteSession = findViewById(R.id.btnDeleteSession);
//        btnSendSession = findViewById(R.id.btnSendSession);
//        progressBar = findViewById(R.id.progressBar);
//    }
//
//    private void setupRecyclerView() {
//        noteCardAdapter = new NoteCardAdapter(noteCards, this::showEditNoteDialog);
//        cardRecyclerView.setLayoutManager(new LinearLayoutManager(this));
//        cardRecyclerView.setAdapter(noteCardAdapter);
//    }
//
//    private void setupButtonListeners() {
//        btnAddSummary.setOnClickListener(v -> {
//            // Check if a summary already exists
//            boolean summaryExists = false;
//            if (noteCards.get(noteCards.size()-1).getTitle().equals("Summary")) {
//                summaryExists = true;
//                showEditNoteDialog(noteCards.get(noteCards.size()-1));
//            }
//
//            if (!summaryExists) {
//                showAddNoteDialog();
//            }
//        });
//
//        btnDeleteSession.setOnClickListener(v -> showDeleteConfirmationDialog());
//
//        btnSendSession.setOnClickListener(v -> showSubmitConfirmationDialog());
//    }
//
//    private void setupBackPressHandler() {
//        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
//            @Override
//            public void handleOnBackPressed() {
//                new AlertDialog.Builder(SendActivity.this)
//                        .setTitle("Cancel Session")
//                        .setMessage("Are you sure you want to cancel? All session data will be lost.")
//                        .setPositiveButton("Yes", (dialog, which) -> {
//                            cleanupAndFinish();
//                        })
//                        .setNegativeButton("No", null)
//                        .show();
//            }
//        });
//    }
//
//    private void showAddNoteDialog() {
//        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
//        EditText etNote = dialogView.findViewById(R.id.etNote);
//        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);
//
//        AlertDialog dialog = new AlertDialog.Builder(this)
//                .setTitle("Add Note")
//                .setView(dialogView)
//                .setPositiveButton("Save", (dialogInterface, i) -> {
//                    String noteText = etNote.getText().toString().trim();
//                    if (!noteText.isEmpty()) {
//                            noteCards.add(new NoteCard(
//                                    "Summary",
//                                    "",
//                                    noteText,
//                                    noteCards.size()));
//
//
//
//                        // Update the RecyclerView
//                        if (noteCardAdapter != null) {
//                            noteCardAdapter.notifyDataSetChanged();
//                        }
//                    }
//                })
//                .setNegativeButton("Cancel", null)
//                .create();
//
//        dialog.show();
//
//    }
//
//    private void showEditNoteDialog(NoteCard noteCard) {
//        String title = noteCard.getTitle();
//        String content = noteCard.getContent();
//        String timestamp = noteCard.getTimestamp();
//        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
//        EditText etNote = dialogView.findViewById(R.id.etNote);
//        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);
//
//        // Pre-fill with existing content
//        etNote.setText(content);
//
//        AlertDialog dialog = new AlertDialog.Builder(this)
//                .setTitle("Edit Note")
//                .setView(dialogView)
//                .setPositiveButton("Save", (dialogInterface, i) -> {
//                    String noteText = etNote.getText().toString().trim();
//                    if (!noteText.isEmpty()) {
//                        // We're editing an existing note
//                        noteCards.set(noteCard.getIndex(), new NoteCard(
//                                title,
//                                timestamp,
//                                noteText,
//                                noteCard.getIndex()));
//
//
//                        // Update the RecyclerView
//                        if (noteCardAdapter != null) {
//                            noteCardAdapter.notifyDataSetChanged();
//                        }
//                    }
//                })
//                .setNeutralButton("Delete", (dialogInterface, i) -> {
//                    // Remove by index
//                    noteCards.remove(noteCard.getIndex());
//
//                    for(int idx = 0; idx < noteCards.size(); idx++) {
//                        noteCards.get(idx).setIndex(idx);
//                    }
//
//                    // Update the RecyclerView
//                    if (noteCardAdapter != null) {
//                        noteCardAdapter.notifyDataSetChanged();
//                    }
//                })
//                .setNegativeButton("Cancel", null)
//                .create();
//
//        dialog.show();
//    }
//
//    private void showDeleteConfirmationDialog() {
//        new AlertDialog.Builder(this)
//                .setTitle("Delete Session")
//                .setMessage("Are you sure you want to delete this session? All data will be permanently lost.")
//                .setPositiveButton("Delete", (dialog, which) -> {
//                    cleanupAndFinish();
//                })
//                .setNegativeButton("Cancel", null)
//                .show();
//    }
//
//    private void showSubmitConfirmationDialog() {
//        new AlertDialog.Builder(this)
//                .setTitle("Submit Session")
//                .setMessage("Are you ready to submit this session?")
//                .setPositiveButton("Submit", (dialog, which) -> {
//                    uploadData();
//                })
//                .setNegativeButton("Cancel", null)
//                .show();
//    }
//
//    private void uploadData() {
//        // Show progress and disable buttons
//        progressBar.setVisibility(View.VISIBLE);
//        btnSendSession.setEnabled(false);
//        btnDeleteSession.setEnabled(false);
//        btnAddSummary.setEnabled(false);
//
//        // Combine notes and summary into a RecordingData object
//        StringBuilder notesBuilder = new StringBuilder();
//        String summary = "";
//        for (NoteCard card : noteCards) {
//            if ("Summary".equals(card.getTitle())) {
//                summary = card.getContent();
//            } else {
//                notesBuilder.append(card.getTitle()).append(":\n")
//                        .append(card.getContent()).append("\n\n");
//            }
//        }
//
//        RecordingData recordingData = new RecordingData(
//                audioFilePath,
//                notesBuilder.toString().trim(),
//                summary
//        );
//
//        // Upload recording using the repository which handles encryption and network request
//        RecordingRepository repository = RecordingRepository.getInstance();
//        repository.uploadRecordingSession(
//                recordingData,
//                noteCards,
//                new RecordingRepository.RecordingSubmissionCallback() {
//            @Override
//            public void onSuccess(SessionSubmissionResponse response) {
//                runOnUiThread(() -> {
//                    progressBar.setVisibility(View.GONE);
//                    showSuccessDialog();
//                });
//            }
//
//            @Override
//            public void onFailure(String errorMessage) {
//                runOnUiThread(() -> {
//                    progressBar.setVisibility(View.GONE);
//                    btnSendSession.setEnabled(true);
//                    btnDeleteSession.setEnabled(true);
//                    btnAddSummary.setEnabled(true);
//                    showErrorDialog();
//                });
//            }
//        });
//    }
//
//    private void showSuccessDialog() {
//        new AlertDialog.Builder(this)
//                .setTitle("Success")
//                .setMessage("Your session has been submitted successfully.")
//                .setPositiveButton("OK", (dialog, which) -> {
//                    cleanupAndFinish();
//                })
//                .setCancelable(false)
//                .show();
//    }
//
//    private void showErrorDialog() {
//        new AlertDialog.Builder(this)
//                .setTitle("Error")
//                .setMessage("Failed to upload session. Please try again.")
//                .setPositiveButton("OK", null)
//                .show();
//    }
//
//    private void cleanupAndFinish() {
//        // Delete the recording file
//        File file = new File(audioFilePath);
//        if (file.exists()) {
//            file.delete();
//        }
//
//        // Clear all data and finish
//        finish();
//    }
//}