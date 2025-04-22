//package com.example.therapyai.ui.sessions.defaultAudio;
//
//import android.os.Bundle;
//import android.util.Log;
//import android.widget.Toast;
//import android.widget.ProgressBar; // Keep ProgressBar if needed globally
//
//import androidx.activity.OnBackPressedCallback;
//import androidx.appcompat.app.AlertDialog;
//import androidx.fragment.app.Fragment;
//import androidx.fragment.app.FragmentManager;
//import androidx.lifecycle.ViewModelProvider; // Use ViewModelProvider
//
//import com.example.therapyai.BaseSessionActivity; // Assuming BaseSessionActivity exists
//import com.example.therapyai.R;
//import com.example.therapyai.data.local.EphemeralPrefs;
//import com.example.therapyai.data.local.models.NoteCard;
//import com.example.therapyai.data.local.models.RecordingData;
//import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
//import com.example.therapyai.data.repository.RecordingRepository;
//import com.example.therapyai.ui.viewmodels.SendViewModel;
//import com.example.therapyai.util.AESUtil;
//import com.example.therapyai.util.Event; // Import Event
//
//import java.io.File;
//import java.util.List;
//import java.util.Optional;
//
//public class SendActivity extends BaseSessionActivity { // Extend your base if needed
//
//    private static final String TAG = "SendActivity";
//    private static final String ADD_SUMMARY_TAG = "AddSummaryFragment";
//    private static final String REVIEW_SUBMIT_TAG = "ReviewSubmitFragment";
//
//    private SendViewModel viewModel;
//    private RecordingData initialRecordingData; // To hold data before ViewModel is ready
//
//    // Global ProgressBar might still be useful if fragments don't have their own
//    // private ProgressBar progressBar;
//
//    @Override
//    protected void onCreate(Bundle savedInstanceState) {
//        super.onCreate(savedInstanceState);
//        setContentView(R.layout.activity_send); // Use the new layout with FragmentContainerView
//
//        // progressBar = findViewById(R.id.activityProgressBar); // Get ref if using global progress
//
//        // --- Get Initial Data ---
//        if (getIntent().hasExtra("recordingData")) {
//            initialRecordingData = (RecordingData) getIntent().getSerializableExtra("recordingData");
//            if (initialRecordingData == null || initialRecordingData.getRawAudioFilePath() == null) {
//                handleDataError("Error: Invalid recording data received.");
//                return;
//            }
//            Log.d(TAG, "Received initial RecordingData.");
//        } else {
//            handleDataError("Error: No recording data provided.");
//            return;
//        }
//
//        // --- Setup ViewModel ---
//        viewModel = new ViewModelProvider(this).get(SendViewModel.class);
//
//        // --- Pass Initial Data to ViewModel (only if ViewModel is newly created) ---
//        if (viewModel.rawAudioFilePath.getValue() == null) {
//            viewModel.setInitialData(initialRecordingData);
//        }
//
//        // --- Setup Initial Fragment ---
//        if (savedInstanceState == null) { // Only add fragment initially, not on rotation
//            navigateToInitialFragment();
//        }
//
//        // --- Observe ViewModel Events ---
//        setupViewModelObservers();
//
//        // --- Handle Back Press ---
//        setupBackPressHandler();
//    }
//
//    private void navigateToInitialFragment() {
//        Fragment initialFragment;
//        String tag;
//        // Check if summary is already valid in ViewModel (handles config changes)
//        if (Boolean.TRUE.equals(viewModel.isSummaryReady.getValue())) {
//            Log.d(TAG, "Summary already ready, navigating to ReviewSubmitFragment");
//            initialFragment = ReviewSubmitFragment.newInstance();
//            tag = REVIEW_SUBMIT_TAG;
//        } else {
//            Log.d(TAG, "Summary not ready, navigating to AddSummaryFragment");
//            initialFragment = AddSummaryFragment.newInstance();
//            tag = ADD_SUMMARY_TAG;
//        }
//        getSupportFragmentManager().beginTransaction()
//                .replace(R.id.fragmentContainerView, initialFragment, tag)
//                .commit();
//    }
//
//    private void setupViewModelObservers() {
//        // Navigate to Review fragment when summary is ready
//        viewModel.isSummaryReady.observe(this, isReady -> {
//            if (Boolean.TRUE.equals(isReady)) {
//                // Check if the review fragment is already displayed to avoid unnecessary transactions
//                Fragment currentFragment = getSupportFragmentManager().findFragmentById(R.id.fragmentContainerView);
//                if (!(currentFragment instanceof ReviewSubmitFragment)) {
//                    Log.d(TAG, "Summary ready signal received, navigating to ReviewSubmitFragment");
//                    getSupportFragmentManager().beginTransaction()
//                            .replace(R.id.fragmentContainerView, ReviewSubmitFragment.newInstance(), REVIEW_SUBMIT_TAG)
//                            .addToBackStack(null) // Optional: allow back navigation to summary edit
//                            .commit();
//                }
//            }
//            // We don't navigate back automatically if summary becomes un-ready
//        });
//
//        // Handle Submit event
//        viewModel.triggerSubmit.observe(this, new Event.EventObserver<>(unit -> {
//            Log.d(TAG, "Submit event observed in Activity.");
//            uploadData();
//        }));
//
//        // Handle Delete event
//        viewModel.triggerDelete.observe(this, new Event.EventObserver<>(unit -> {
//            Log.d(TAG, "Delete event observed in Activity.");
//            showDeleteConfirmationDialog(); // Show confirmation before actual deletion
//        }));
//
//        // Handle Loading state (if using global progress bar)
//        /*
//        viewModel.isLoading.observe(this, isLoading -> {
//             if (progressBar != null) {
//                 progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
//             }
//        });
//        */
//    }
//
//    private void handleDataError(String errorMessage) {
//        Log.e(TAG, errorMessage);
//        Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
//        finish(); // Close activity on critical data error
//    }
//
//
//    // --- Upload and Cleanup Logic (Moved from original SendActivityBase) ---
//
//    private void uploadData() {
//        String filePath = viewModel.rawAudioFilePath.getValue();
//        // Get combined notes directly from ViewModel's LiveData
//        List<NoteCard> notesToUpload = viewModel.combinedNotes.getValue();
//
//        if (filePath == null || notesToUpload == null) {
//            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_missing_data_upload));
//            viewModel.setLoading(false); // Ensure loading state is reset
//            return;
//        }
//
//        // Final check for summary presence and content before upload
//        Optional<NoteCard> summaryOpt = notesToUpload.stream().filter(n -> "Summary".equals(n.getTitle())).findFirst();
//        if (!summaryOpt.isPresent() || summaryOpt.get().getContent().trim().isEmpty()) {
//            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_summary_cannot_be_empty_submit));
//            viewModel.setLoading(false);
//            // Consider navigating back to AddSummary or showing edit dialog if possible
//            return;
//        }
//
//
//        viewModel.setLoading(true); // Handled by fragment's progress bar now usually
//
//        RecordingRepository repository = RecordingRepository.getInstance();
//        repository.uploadRecordingSession(
//                filePath,
//                notesToUpload,
//                new RecordingRepository.RecordingSubmissionCallback() {
//                    @Override
//                    public void onSuccess(SessionSubmissionResponse response) {
//                        runOnUiThread(() -> {
//                            viewModel.setLoading(false);
//                            Log.d(TAG, "Upload successful: " + response);
//                            showSuccessDialog(); // Leads to cleanupAndFinish(false)
//                        });
//                    }
//
//                    @Override
//                    public void onFailure(String errorMessage) {
//                        runOnUiThread(() -> {
//                            viewModel.setLoading(false);
//                            Log.e(TAG, "Upload failed: " + errorMessage);
//                            showErrorDialog(getString(R.string.dialog_title_upload_failed), errorMessage);
//                        });
//                    }
//                });
//    }
//
//    private void showSuccessDialog() {
//        new AlertDialog.Builder(this)
//                .setTitle(R.string.dialog_title_success)
//                .setMessage(R.string.dialog_message_success_upload)
//                .setPositiveButton(R.string.button_ok, (dialog, which) -> {
//                    cleanupAndFinish(false); // SUCCESS
//                })
//                .setCancelable(false)
//                .show();
//    }
//
//    private void showDeleteConfirmationDialog() {
//        new AlertDialog.Builder(this)
//                .setTitle(R.string.dialog_title_delete_session)
//                .setMessage(R.string.dialog_message_delete_session)
//                .setPositiveButton(R.string.button_delete, (dialog, which) -> {
//                    cleanupAndFinish(true); // DELETE CONFIRMED
//                })
//                .setNegativeButton(R.string.button_cancel, (dialog, which) -> {
//                    viewModel.setLoading(false); // Reset loading state if cancelled
//                })
//                .setOnCancelListener(dialog -> {
//                    viewModel.setLoading(false); // Also reset if dismissed
//                })
//                .show();
//    }
//
//
//    private void showErrorDialog(String title, String message) {
//        // Ensure loading is off when showing error
//        viewModel.setLoading(false);
//        // Append connection advice if it's a generic upload failure title
//        String fullMessage = message;
//        if (title.equals(getString(R.string.dialog_title_upload_failed))) {
//            fullMessage += "\n\n" + getString(R.string.error_check_connection);
//        }
//        new AlertDialog.Builder(this)
//                .setTitle(title)
//                .setMessage(fullMessage)
//                .setPositiveButton(R.string.button_ok, null)
//                .show();
//    }
//
//
//    private void setupBackPressHandler() {
//        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
//            @Override
//            public void handleOnBackPressed() {
//                // Check if loading/uploading
//                if (Boolean.TRUE.equals(viewModel.isLoading.getValue())) {
//                    Toast.makeText(SendActivity.this, R.string.toast_upload_in_progress, Toast.LENGTH_SHORT).show();
//                    return; // Don't allow back press during critical operation
//                }
//
//                FragmentManager fm = getSupportFragmentManager();
//                Fragment currentFragment = fm.findFragmentById(R.id.fragmentContainerView);
//
//                if (currentFragment instanceof ReviewSubmitFragment && fm.getBackStackEntryCount() > 0) {
//                    // If on Review screen AND we can go back (to AddSummary), just pop backstack
//                    fm.popBackStack();
//                } else {
//                    // If on AddSummary screen, or on Review screen with no backstack, show discard dialog
//                    showDiscardConfirmationDialog();
//                }
//            }
//        });
//    }
//
//    private void showDiscardConfirmationDialog() {
//        new AlertDialog.Builder(SendActivity.this)
//                .setTitle(R.string.dialog_title_cancel_submission)
//                .setMessage(R.string.dialog_message_cancel_submission)
//                .setPositiveButton(R.string.button_yes_discard, (dialog, which) -> {
//                    cleanupAndFinish(true); // DISCARD CONFIRMED
//                })
//                .setNegativeButton(R.string.button_no_stay, null)
//                .show();
//    }
//
//    /**
//     * Cleans up temporary files and finishes the activity.
//     * @param isDeletion True if this is called due to explicit deletion or cancellation/discard.
//     */
//    private void cleanupAndFinish(boolean isDeletion) {
//        Log.d(TAG, "Cleanup and Finish called. Is Deletion: " + isDeletion);
//        String filePath = viewModel.rawAudioFilePath.getValue(); // Get path from VM
//
//        if (filePath != null) {
//            File rawFile = new File(filePath);
//            if (rawFile.exists()) {
//                Log.d(TAG, "Deleting raw audio file: " + rawFile.getAbsolutePath());
//                AESUtil.secureDelete(rawFile);
//            } else {
//                Log.w(TAG, "Raw audio file not found for deletion: " + filePath);
//            }
//        } else {
//            Log.w(TAG, "Audio file path was null during cleanup.");
//        }
//
//        // No need to clear local lists, ViewModel will be destroyed with Activity scope
//
//        if (isDeletion) {
//            logAuditEvent("SESSION_DISCARDED", "User discarded session.");
//        } else {
//            logAuditEvent("SESSION_SUBMITTED", "User submitted session successfully."); // More specific log
//        }
//
//        finish(); // Close the activity
//    }
//
//    private void logAuditEvent(String eventType, String details) {
//        // Consider adding session ID if available
//        Log.i("AUDIT_EVENT", eventType + ": " + details + " (User: " + EphemeralPrefs.getInstance().getUserId() + ")");
//    }
//}
//
////package com.example.therapyai.ui.sessions.defaultAudio;
////
////import android.os.Bundle;
////import android.util.Log;
////import android.view.LayoutInflater;
////import android.view.View;
////import android.widget.EditText;
////import android.widget.ProgressBar;
////import android.widget.Toast;
////
////import androidx.activity.OnBackPressedCallback;
////import androidx.appcompat.app.AlertDialog;
////import androidx.recyclerview.widget.LinearLayoutManager;
////import androidx.recyclerview.widget.RecyclerView;
////
////import com.example.therapyai.R;
////import com.example.therapyai.BaseSessionActivity;
////import com.example.therapyai.data.local.EphemeralPrefs;
////import com.example.therapyai.data.local.models.NoteCard;
////import com.example.therapyai.data.local.models.RecordingData;
////import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
////import com.example.therapyai.data.repository.RecordingRepository;
////import com.example.therapyai.ui.adapters.NoteCardAdapter;
////import com.example.therapyai.util.AESUtil;
////import com.google.android.material.button.MaterialButton;
////
////import java.io.File;
////import java.util.ArrayList;
////import java.util.Optional;
////
////
////public class SendActivity extends BaseSessionActivity {
////
////    private static final String TAG = "SendActivity";
////
////    private RecordingData recordingData;
////    private ArrayList<NoteCard> noteCards = new ArrayList<>();
////    private RecyclerView cardRecyclerView;
////    private NoteCardAdapter noteCardAdapter;
//////    private MaterialButton btnAddSummary;
////    private MaterialButton btnDeleteSession;
////    private MaterialButton btnSendSession;
////    private ProgressBar progressBar;
////
////
////    @Override
////    protected void onCreate(Bundle savedInstanceState) {
////        super.onCreate(savedInstanceState);
////        setContentView(R.layout.activity_send);
////
////        if (getIntent().hasExtra("recordingData")) {
////            recordingData = (RecordingData) getIntent().getSerializableExtra("recordingData");
////            if (recordingData != null && recordingData.getRawAudioFilePath() != null) {
////                if (recordingData.getNoteCards() != null) {
////                    noteCards.addAll(recordingData.getNoteCards());
////                }
////                Log.d(TAG, "Received RecordingData. File: " + recordingData.getRawAudioFilePath() + ", Notes: " + noteCards.size());
////            } else {
////                handleDataError("Error: Invalid recording data received.");
////                return;
////            }
////        } else {
////            handleDataError("Error: No recording data provided.");
////            return;
////        }
////
////        // Initialize views
////        initializeViews();
////        setupRecyclerView();
////        setupButtonListeners();
//////        updateSummaryButtonState();
////        setupBackPressHandler();
////
////        if (!hasSummaryNote()) {
////
////            // Disable buttons until summary is added
////            setButtonsEnabled(false);
////            // Show mandatory dialog - user must complete or discard
////            showMandatoryAddSummaryDialog();
////        } else {
////            // Summary already exists (e.g., activity recreated), enable buttons
////            setButtonsEnabled(true);
////            // Ensure summary isn't empty if activity was recreated with an empty one (edge case)
////            Optional<NoteCard> summaryOpt = findSummaryNote();
////            if (summaryOpt.isPresent() && summaryOpt.get().getContent().trim().isEmpty()){
////                Log.w(TAG, "Activity started with an existing but empty summary. Forcing edit.");
////                setButtonsEnabled(false); // Disable buttons again
////                showEditNoteDialog(summaryOpt.get()); // Force edit immediately
////            }
////        }
////    }
////
////    private void handleDataError(String errorMessage) {
////        Log.e(TAG, errorMessage);
////        Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
////        finish();
////    }
////
////    private void initializeViews() {
////        cardRecyclerView = findViewById(R.id.cardRecyclerView);
//////        btnAddSummary = findViewById(R.id.btnAddSummary);
////        btnDeleteSession = findViewById(R.id.btnDeleteSession);
////        btnSendSession = findViewById(R.id.btnSendSession);
////        progressBar = findViewById(R.id.progressBar);
////    }
////
////    private void setupRecyclerView() {
////        noteCardAdapter = new NoteCardAdapter(noteCards, this::showEditNoteDialog);
////        cardRecyclerView.setLayoutManager(new LinearLayoutManager(this));
////        cardRecyclerView.setAdapter(noteCardAdapter);
////    }
////
////    private void setupButtonListeners() {
//////        btnAddSummary.setOnClickListener(v -> handleAddOrEditSummary());
////        btnDeleteSession.setOnClickListener(v -> showDeleteConfirmationDialog());
////        btnSendSession.setOnClickListener(v -> showSubmitConfirmationDialog());
////    }
////
////    private void handleAddOrEditSummary() {
////        Optional<NoteCard> existingSummary = findSummaryNote();
////
////        if (existingSummary.isPresent()) {
////            showEditNoteDialog(existingSummary.get());
////        } else {
////            if (!hasSummaryNote()) {
////                showAddNoteDialog(true);
////            } else {
////                Log.w(TAG, "Attempted to add a summary when one already exists.");
////                findSummaryNote().ifPresent(this::showEditNoteDialog);
////            }
////        }
////    }
////
////    private boolean hasSummaryNote() {
////        return noteCards.stream().anyMatch(card -> "Summary".equals(card.getTitle()));
////    }
////    private Optional<NoteCard> findSummaryNote() {
////        return noteCards.stream()
////                .filter(card -> "Summary".equals(card.getTitle()))
////                .findFirst();
////    }
////
//////    private void updateSummaryButtonState() {
//////        if (btnAddSummary == null) return; // Guard against null views
//////
//////        if (hasSummaryNote()) {
//////            btnAddSummary.setText(getString(R.string.button_edit_summary));
//////        } else {
//////            btnAddSummary.setText(getString(R.string.button_add_summary));
//////        }
//////    }
////
////    /**
////     * Shows the dialog to add a summary note. This version is mandatory.
////     * The user MUST enter text to Save, or choose Discard Session.
////     */
////    private void showMandatoryAddSummaryDialog() {
////        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
////        EditText etNote = dialogView.findViewById(R.id.etNote);
////        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);
////
////        AlertDialog dialog = new AlertDialog.Builder(this)
////                .setTitle(getString(R.string.dialog_title_add_summary_mandatory))
////                .setView(dialogView)
////                .setCancelable(false) // Prevent closing by tapping outside
////                .setPositiveButton(R.string.button_save, null) // Override below
////                .setNegativeButton(R.string.button_discard_session, (dialogInterface, i) -> {
////                    showDeleteConfirmationDialog();
////                    setButtonsEnabled(true);
////                })
////                .create();
////
////        dialog.setOnShowListener(dialogInterface -> {
////            // Override the Positive button listener AFTER the dialog is shown
////            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
////                String noteText = etNote.getText().toString().trim();
////                if (!noteText.isEmpty()) {
////                    // --- Save Action ---
////                    if (!hasSummaryNote()) { // Add new summary
////                        noteCards.add(new NoteCard("Summary", "", noteText, noteCards.size()));
////                        noteCardAdapter.notifyItemInserted(noteCards.size() - 1);
////                        cardRecyclerView.scrollToPosition(noteCards.size() - 1);
////                        setButtonsEnabled(true); // Enable main buttons
////                        dialog.dismiss(); // SUCCESS: Close dialog
////                    } else { // Should ideally not happen in this flow, but handle defensively
////                        Log.w(TAG, "Attempted to add mandatory summary when one already exists. Updating instead.");
////                        findSummaryNote().ifPresent(existingSummary -> {
////                            existingSummary.setContent(noteText);
////                            int index = noteCards.indexOf(existingSummary);
////                            if(index != -1) noteCardAdapter.notifyItemChanged(index);
////                        });
////                        setButtonsEnabled(true);
////                        dialog.dismiss(); // Close dialog
////                    }
////                    // --- End Save Action ---
////                } else {
////                    // --- Validation Failed ---
////                    etNote.setError(getString(R.string.error_summary_cannot_be_empty));
////                    Toast.makeText(this, R.string.error_summary_cannot_be_empty, Toast.LENGTH_SHORT).show();
////                    // DO NOT DISMISS THE DIALOG
////                }
////            });
////        });
////
////        dialog.show();
////    }
////
////
////    private void showAddNoteDialog(boolean isSummary) {
////        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
////        EditText etNote = dialogView.findViewById(R.id.etNote);
////        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);
////
////        String dialogTitle = isSummary ? getString(R.string.dialog_title_add_summary) : getString(R.string.dialog_title_add_note);
////
////        new AlertDialog.Builder(this)
////                .setTitle(dialogTitle)
////                .setView(dialogView)
////                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
////                    String noteText = etNote.getText().toString().trim();
////                    if (!noteText.isEmpty()) {
////                        String title = isSummary ? "Summary" : getString(R.string.note_title_generic, getNextGenericNoteIndex());
////                        noteCards.add(new NoteCard(title, "", noteText, noteCards.size()));
////                        noteCardAdapter.notifyItemInserted(noteCards.size() - 1);
////                        cardRecyclerView.scrollToPosition(noteCards.size() - 1);
////                    }
////                })
////                .setNegativeButton(R.string.button_cancel, null)
////                .show();
////    }
////
////    private int getNextGenericNoteIndex() {
////        long genericNoteCount = noteCards.stream()
////                .filter(n -> n.getTitle() != null && !n.getTitle().equals("Summary"))
////                .count();
////        return (int) genericNoteCount + 1;
////    }
////
////
////    private void showEditNoteDialog(NoteCard noteCardToEdit) {
////        int currentAdapterPosition = noteCards.indexOf(noteCardToEdit);
////        if (currentAdapterPosition == -1) {
////            Log.e(TAG, "Could not find note to edit in current list.");
////            Toast.makeText(this, "Error finding note.", Toast.LENGTH_SHORT).show();
////
////            return;
////        }
////        final int adapterPos = currentAdapterPosition;
////
////        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
////        EditText etNote = dialogView.findViewById(R.id.etNote);
////        // ... (setup view) ...
////        etNote.setText(noteCardToEdit.getContent());
////
////        String dialogTitle = getString(R.string.dialog_title_edit_note) + " (" + noteCardToEdit.getTitle() + ")";
////        boolean isSummary = "Summary".equals(noteCardToEdit.getTitle());
////
////        AlertDialog dialog = new AlertDialog.Builder(this)
////                .setTitle(dialogTitle)
////                .setView(dialogView)
////                .setPositiveButton(R.string.button_save, null)
////                .setNegativeButton(R.string.button_cancel, null)
////                // --- Conditionally add Delete button ---
////                .setNeutralButton(isSummary ? null : getString(R.string.button_delete) , // Text is null if summary
////                        isSummary ? null : (dialogInterface, i) -> { // Listener is null if summary
////                            // Delete action for non-summary notes
////                            noteCards.remove(adapterPos);
////                            // Re-index
////                            for (int j = adapterPos; j < noteCards.size(); j++) {
////                                noteCards.get(j).setIndex(noteCards.get(j).getIndex() - 1);
////                            }
////                            noteCardAdapter.notifyItemRemoved(adapterPos);
////                            noteCardAdapter.notifyItemRangeChanged(adapterPos, noteCards.size() - adapterPos);
////                        })
////                .create();
////
////
////        dialog.setOnShowListener(dialogInterface -> {
////            // Override the Positive button listener AFTER the dialog is shown
////            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
////                String updatedNoteText = etNote.getText().toString().trim();
////
////                // --- Validation for Summary ---
////                if (isSummary && updatedNoteText.isEmpty()) {
////                    etNote.setError(getString(R.string.error_summary_cannot_be_empty));
////                    Toast.makeText(this, R.string.error_summary_cannot_be_empty, Toast.LENGTH_SHORT).show();
////                    return; // Stop processing this click
////                }
////                // --- End Validation ---
////
////
////                // --- Save Action (if valid or not summary) ---
////                if (!updatedNoteText.equals(noteCardToEdit.getContent())) {
////                    noteCardToEdit.setContent(updatedNoteText);
////                    noteCards.set(adapterPos, noteCardToEdit);
////                    noteCardAdapter.notifyItemChanged(adapterPos);
////                    // If editing summary made it valid, ensure buttons are enabled
////                    if(isSummary) {
////                        setButtonsEnabled(true);
////                    }
////
////                }
////                dialog.dismiss(); // SUCCESS or no change: Close dialog
////            });
////
////            // Hide delete button physically if it was created with null text/listener
////            if(isSummary && dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
////                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
////            }
////        });
////
////
////        dialog.show();
////    }
////
////
////    // --- Confirmation Dialogs ---
////
////    private void showDeleteConfirmationDialog() {
////        new AlertDialog.Builder(this)
////                .setTitle(R.string.dialog_title_delete_session)
////                .setMessage(R.string.dialog_message_delete_session)
////                .setPositiveButton(R.string.button_delete, (dialog, which) -> {
////                    cleanupAndFinish(true); // Delete confirmed
////                })
////                .setNegativeButton(R.string.button_cancel, null)
////                .show();
////    }
////
////    private void showSubmitConfirmationDialog() {
////        Optional<NoteCard> summaryOpt = findSummaryNote();
////        if (!summaryOpt.isPresent() || summaryOpt.get().getContent().trim().isEmpty()) {
////            Log.w(TAG, "Submit blocked: Summary missing or empty.");
////            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_summary_cannot_be_empty_submit));
////            if (!summaryOpt.isPresent()) {
////                showMandatoryAddSummaryDialog(); // Should not happen, but safe fallback
////            } else {
////                showEditNoteDialog(summaryOpt.get()); // Force edit of empty summary
////            }
////            return;
////        }
////        String message = getString(R.string.dialog_message_submit_session);
////        new AlertDialog.Builder(this)
////                .setTitle(R.string.dialog_title_submit_session)
////                .setMessage(message)
////                .setPositiveButton(R.string.button_submit, (dialog, which) -> {
////                    uploadData();
////                })
////                .setNegativeButton(R.string.button_cancel, null)
////                .show();
////    }
////
////
////    // --- Upload and Cleanup ---
////
////    private void uploadData() {
////        if (recordingData == null || recordingData.getRawAudioFilePath() == null) {
////            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_missing_data_upload));
////            return;
////        }
////
////        Optional<NoteCard> summaryOpt = findSummaryNote();
////        if (!summaryOpt.isPresent() || summaryOpt.get().getContent().trim().isEmpty()) {
////            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_summary_cannot_be_empty_submit));
////            return;
////        }
////
////        progressBar.setVisibility(View.VISIBLE);
////        setButtonsEnabled(false);
////
////        RecordingRepository repository = RecordingRepository.getInstance();
////        repository.uploadRecordingSession(
////                recordingData.getRawAudioFilePath(),
////                noteCards,
////                new RecordingRepository.RecordingSubmissionCallback() {
////                    @Override
////                    public void onSuccess(SessionSubmissionResponse response) {
////                        runOnUiThread(() -> {
////                            progressBar.setVisibility(View.GONE);
////                            Log.d(TAG, "Upload successful: " + response);
////                            showSuccessDialog();
////                        });
////                    }
////
////                    @Override
////                    public void onFailure(String errorMessage) {
////                        runOnUiThread(() -> {
////                            progressBar.setVisibility(View.GONE);
////                            setButtonsEnabled(true);
////                            Log.e(TAG, "Upload failed: " + errorMessage);
////                            showErrorDialog(getString(R.string.dialog_title_upload_failed), errorMessage);
////                        });
////                    }
////                });
////    }
////
////
////    private void setButtonsEnabled(boolean enabled) {
//////        btnAddSummary.setEnabled(enabled);
////        btnDeleteSession.setEnabled(enabled);
////        btnSendSession.setEnabled(enabled);
////        cardRecyclerView.setEnabled(enabled);
////    }
////
////    private void showSuccessDialog() {
////        new AlertDialog.Builder(this)
////                .setTitle(R.string.dialog_title_success)
////                .setMessage(R.string.dialog_message_success_upload)
////                .setPositiveButton(R.string.button_ok, (dialog, which) -> {
////                    cleanupAndFinish(false);
////                })
////                .setCancelable(false)
////                .show();
////    }
////
////    private void showErrorDialog(String title, String message) {
////        new AlertDialog.Builder(this)
////                .setTitle(title)
////                .setMessage(message)
////                .setPositiveButton(R.string.button_ok, null)
////                .show();
////    }
////
////
////    private void setupBackPressHandler() {
////        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
////            @Override
////            public void handleOnBackPressed() {
////                new AlertDialog.Builder(SendActivity.this)
////                        .setTitle(R.string.dialog_title_cancel_submission)
////                        .setMessage(R.string.dialog_message_cancel_submission)
////                        .setPositiveButton(R.string.button_yes_discard, (dialog, which) -> {
////                            cleanupAndFinish(true);
////                            setEnabled(false);
////                            handleOnBackPressed();
////                        })
////                        .setNegativeButton(R.string.button_no_stay, null)
////                        .show();
////            }
////        });
////    }
////
////    /**
////     * Cleans up temporary files and finishes the activity.
////     * @param isDeletion True if this is called due to explicit deletion or cancellation.
////     */
////    private void cleanupAndFinish(boolean isDeletion) {
////        Log.d(TAG, "Cleanup and Finish called. Is Deletion: " + isDeletion);
////        if (recordingData != null && recordingData.getRawAudioFilePath() != null) {
////            File rawFile = new File(recordingData.getRawAudioFilePath());
////            if (rawFile.exists()) {
////                Log.d(TAG, "Deleting raw audio file: " + rawFile.getAbsolutePath());
////                AESUtil.secureDelete(rawFile);
////            } else {
////                Log.w(TAG, "Raw audio file not found for deletion: " + recordingData.getRawAudioFilePath());
////            }
////        } else {
////            Log.w(TAG, "RecordingData or file path was null during cleanup.");
////        }
////
////        noteCards.clear();
////        recordingData = null;
////
////        if (isDeletion) {
////            logAuditEvent("SESSION_DISCARDED", "User discarded session from SendActivity.");
////        } else {
////            logAuditEvent("SESSION_SUBMITTED_OR_CLOSED", "User closed SendActivity after potential submission.");
////        }
////
////        finish(); // Close the activity
////    }
////
////    private void logAuditEvent(String eventType, String details) {
////        Log.i("AUDIT_EVENT", eventType + ": " + details + " (User: " + EphemeralPrefs.getInstance().getUserId() + ")");
////    }
////}