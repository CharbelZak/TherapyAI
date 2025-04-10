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
import com.example.therapyai.util.AESUtil;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.Optional;


public class SendActivity extends AppCompatActivity {

    private static final String TAG = "SendActivity";

    private RecordingData recordingData;
    private ArrayList<NoteCard> noteCards = new ArrayList<>();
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

        if (getIntent().hasExtra("recordingData")) {
            recordingData = (RecordingData) getIntent().getSerializableExtra("recordingData");
            if (recordingData != null && recordingData.getRawAudioFilePath() != null) {
                if (recordingData.getNoteCards() != null) {
                    noteCards.addAll(recordingData.getNoteCards());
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
        updateSummaryButtonState();
        setupBackPressHandler();
    }

    private void handleDataError(String errorMessage) {
        Log.e(TAG, errorMessage);
        Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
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
        noteCardAdapter = new NoteCardAdapter(noteCards, this::showEditNoteDialog);
        cardRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        cardRecyclerView.setAdapter(noteCardAdapter);
    }

    private void setupButtonListeners() {
        btnAddSummary.setOnClickListener(v -> handleAddOrEditSummary());
        btnDeleteSession.setOnClickListener(v -> showDeleteConfirmationDialog());
        btnSendSession.setOnClickListener(v -> showSubmitConfirmationDialog());
    }

    private void handleAddOrEditSummary() {
        Optional<NoteCard> existingSummary = findSummaryNote();

        if (existingSummary.isPresent()) {
            showEditNoteDialog(existingSummary.get());
        } else {
            if (!hasSummaryNote()) {
                showAddNoteDialog(true);
            } else {
                Log.w(TAG, "Attempted to add a summary when one already exists.");
                findSummaryNote().ifPresent(this::showEditNoteDialog);
            }
        }
    }

    private boolean hasSummaryNote() {
        return noteCards.stream().anyMatch(card -> "Summary".equals(card.getTitle()));
    }
    private Optional<NoteCard> findSummaryNote() {
        return noteCards.stream()
                .filter(card -> "Summary".equals(card.getTitle()))
                .findFirst();
    }

    private void updateSummaryButtonState() {
        if (btnAddSummary == null) return; // Guard against null views

        if (hasSummaryNote()) {
            btnAddSummary.setText(getString(R.string.button_edit_summary));
        } else {
            btnAddSummary.setText(getString(R.string.button_add_summary));
        }
    }


    private void showAddNoteDialog(boolean isSummary) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);

        String dialogTitle = isSummary ? getString(R.string.dialog_title_add_summary) : getString(R.string.dialog_title_add_note);

        new AlertDialog.Builder(this)
                .setTitle(dialogTitle)
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                        String title = isSummary ? "Summary" : getString(R.string.note_title_generic, getNextGenericNoteIndex());
                        noteCards.add(new NoteCard(title, "", noteText, noteCards.size()));
                        noteCardAdapter.notifyItemInserted(noteCards.size() - 1);
                        cardRecyclerView.scrollToPosition(noteCards.size() - 1);
                        if (isSummary) {
                            updateSummaryButtonState();
                        }
                    }
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    private int getNextGenericNoteIndex() {
        long genericNoteCount = noteCards.stream()
                .filter(n -> n.getTitle() != null && !n.getTitle().equals("Summary"))
                .count();
        return (int) genericNoteCount + 1;
    }


    private void showEditNoteDialog(NoteCard noteCardToEdit) {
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


        builder.setNeutralButton(R.string.button_delete, (dialogInterface, i) -> {
            noteCards.remove(adapterPos);
            for (int j = adapterPos; j < noteCards.size(); j++) {
                noteCards.get(j).setIndex(noteCards.get(j).getIndex() -1);
            }
            noteCardAdapter.notifyItemRemoved(adapterPos);
            noteCardAdapter.notifyItemRangeChanged(adapterPos, noteCards.size() - adapterPos);
            if (isSummary) {
                updateSummaryButtonState();
            }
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
        String message = getString(R.string.dialog_message_submit_session);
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
        setButtonsEnabled(false);

        RecordingRepository repository = RecordingRepository.getInstance();
        repository.uploadRecordingSession(
                recordingData.getRawAudioFilePath(),
                noteCards,
                new RecordingRepository.RecordingSubmissionCallback() {
                    @Override
                    public void onSuccess(SessionSubmissionResponse response) {
                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            Log.d(TAG, "Upload successful: " + response);
                            showSuccessDialog();
                        });
                    }

                    @Override
                    public void onFailure(String errorMessage) {
                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            setButtonsEnabled(true);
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
        cardRecyclerView.setEnabled(enabled);
    }

    private void showSuccessDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_success)
                .setMessage(R.string.dialog_message_success_upload)
                .setPositiveButton(R.string.button_ok, (dialog, which) -> {
                    cleanupAndFinish(false);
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


    private void setupBackPressHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                new AlertDialog.Builder(SendActivity.this)
                        .setTitle(R.string.dialog_title_cancel_submission)
                        .setMessage(R.string.dialog_message_cancel_submission)
                        .setPositiveButton(R.string.button_yes_discard, (dialog, which) -> {
                            cleanupAndFinish(true);
                            setEnabled(false);
                            handleOnBackPressed();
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
        if (recordingData != null && recordingData.getRawAudioFilePath() != null) {
            File rawFile = new File(recordingData.getRawAudioFilePath());
            if (rawFile.exists()) {
                Log.d(TAG, "Deleting raw audio file: " + rawFile.getAbsolutePath());
                AESUtil.secureDelete(rawFile);
            } else {
                Log.w(TAG, "Raw audio file not found for deletion: " + recordingData.getRawAudioFilePath());
            }
        } else {
            Log.w(TAG, "RecordingData or file path was null during cleanup.");
        }

        noteCards.clear();
        recordingData = null;

        if (isDeletion) {
            logAuditEvent("SESSION_DISCARDED", "User discarded session from SendActivity.");
        } else {
            logAuditEvent("SESSION_SUBMITTED_OR_CLOSED", "User closed SendActivity after potential submission.");
        }

        finish(); // Close the activity
    }

    private void logAuditEvent(String eventType, String details) {
        Log.i("AUDIT_EVENT", eventType + ": " + details + " (User: " + EphemeralPrefs.getInstance().getUserId() + ")");
    }
}