package com.example.therapyai.ui.sessions.defaultAudio; // Keep package or move to common sessions package

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.ui.adapters.NoteCardAdapter; // Ensure this adapter exists and works
import com.example.therapyai.ui.viewmodels.SessionViewModel; // <<< Use SessionViewModel
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ReviewSubmitFragment extends Fragment {

    private static final String TAG = "ReviewSubmitFragment";
    private SessionViewModel viewModel; // <<< Use SessionViewModel
    private RecyclerView cardRecyclerView;
    private NoteCardAdapter noteCardAdapter; // <<< Needs updateNotes and getCurrentNotes methods
    private MaterialButton btnDeleteSession;
    private MaterialButton btnSendSession;
//    private ProgressBar progressBar;

    public static ReviewSubmitFragment newInstance() {
        return new ReviewSubmitFragment();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate");
        // Get the Activity-scoped SessionViewModel
        viewModel = new ViewModelProvider(requireActivity()).get(SessionViewModel.class);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        Log.d(TAG, "onCreateView");
        View view = inflater.inflate(R.layout.fragment_review_submit, container, false);
        initializeViews(view);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Log.d(TAG, "onViewCreated");
        setupRecyclerView();
        setupButtonListeners();

        Boolean currentLoadingState = viewModel.isLoading.getValue();
        Log.d(TAG, "Initial isLoading state check from ViewModel: " + currentLoadingState);
        boolean buttonsEnabledInitially = (currentLoadingState == null || !currentLoadingState);
        if (btnDeleteSession != null) {
            btnDeleteSession.setEnabled(buttonsEnabledInitially);
            Log.d(TAG,"Setting initial delete button enabled: " + buttonsEnabledInitially);
        }
        if (btnSendSession != null) {
            btnSendSession.setEnabled(buttonsEnabledInitially);
            Log.d(TAG,"Setting initial send button enabled: " + buttonsEnabledInitially);
        }

        setupViewModelObservers();
    }

    private void initializeViews(View view) {
        cardRecyclerView = view.findViewById(R.id.cardRecyclerView_review);
        btnDeleteSession = view.findViewById(R.id.btnDeleteSession_review);
        btnSendSession = view.findViewById(R.id.btnSendSession_review);
    }

    private void setupRecyclerView() {
        // Initialize adapter - requires NoteCardAdapter to exist and have updateNotes/getCurrentNotes
        // Let's assume a simple constructor and methods for now:
        noteCardAdapter = new NoteCardAdapter(new ArrayList<>(), this::showEditNoteDialog);
        cardRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        cardRecyclerView.setAdapter(noteCardAdapter);
    }

    private void setupButtonListeners() {
        // Trigger actions in the ViewModel; Activity will observe these triggers
        btnDeleteSession.setOnClickListener(v -> {
            Log.d(TAG, "Delete button clicked. Requesting delete from ViewModel.");
            viewModel.requestDelete();
        });
        btnSendSession.setOnClickListener(v -> {
            Log.d(TAG, "Submit button clicked. Requesting submit from ViewModel.");
            viewModel.requestSubmit();
        });
    }

    private void setupViewModelObservers() {
        // Observe combined notes from ViewModel
        viewModel.combinedNotes.observe(getViewLifecycleOwner(), notes -> {
            Log.d(TAG, "Observed combined notes update. Count: " + (notes != null ? notes.size() : 0));
            if (notes != null && noteCardAdapter != null) {
                noteCardAdapter.updateNotes(new ArrayList<>(notes)); // Update adapter's data
            } else if (noteCardAdapter != null) {
                noteCardAdapter.updateNotes(new ArrayList<>()); // Clear adapter if notes are null
            }
        });

        // Observe loading state from ViewModel
        viewModel.isLoading.observe(getViewLifecycleOwner(), isLoading -> {
            Log.d(TAG,"Observed isLoading update: " + isLoading);
//            if (progressBar != null) progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            if (btnDeleteSession != null) btnDeleteSession.setEnabled(!isLoading);
            if (btnSendSession != null) btnSendSession.setEnabled(!isLoading);
            // Optional: Disable RecyclerView interaction during loading
            // if (cardRecyclerView != null) cardRecyclerView.setEnabled(!isLoading);
        });
    }

    // --- Edit Note Dialog (Uses SessionViewModel for updates/deletes) ---
    private void showEditNoteDialog(NoteCard noteCardToEdit) {
        if (getContext() == null || noteCardAdapter == null) {
            Log.e(TAG,"Cannot show edit dialog, context or adapter is null.");
            return;
        }

        // Find the note in the adapter's current list to ensure consistency
        List<NoteCard> currentNotes = noteCardAdapter.getCurrentNotes(); // Assumes this method exists
        int currentAdapterPosition = -1;
        for(int i=0; i<currentNotes.size(); i++){
            // Use a reliable comparison (e.g., index and title, or a unique ID if available)
            if(currentNotes.get(i).getIndex() == noteCardToEdit.getIndex() &&
                    Objects.equals(currentNotes.get(i).getTitle(), noteCardToEdit.getTitle())) {
                currentAdapterPosition = i;
                break;
            }
        }

        if (currentAdapterPosition == -1) {
            Log.e(TAG, "Could not find note to edit in adapter's list: " + noteCardToEdit.getTitle());
            Toast.makeText(getContext(), "Error finding note.", Toast.LENGTH_SHORT).show();
            return;
        }
        // Note: We don't strictly need the adapterPos anymore since we use ViewModel actions,
        // but it's good for context.

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE); // Hide timestamp checkbox
        etNote.setText(noteCardToEdit.getContent());

        String dialogTitle = getString(R.string.dialog_title_edit_note) + " (" + noteCardToEdit.getTitle() + ")";
        boolean isSummary = "Summary".equals(noteCardToEdit.getTitle());

        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(requireContext())
                .setTitle(dialogTitle)
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, null) // Override below
                .setNegativeButton(R.string.button_cancel, null);

        // --- Conditionally add Delete button (Neutral) ---
        if (!isSummary) {
            dialogBuilder.setNeutralButton(getString(R.string.button_delete), (dialogInterface, i) -> {
                Log.d(TAG, "Delete (Neutral) button clicked for note: " + noteCardToEdit.getTitle());
                viewModel.deleteOtherNote(noteCardToEdit); // Use ViewModel to delete
            });
        }

        AlertDialog dialog = dialogBuilder.create();

        dialog.setOnShowListener(dialogInterface -> {
            // Override positive button listener
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String updatedNoteText = etNote.getText().toString().trim();

                // --- Validation for Summary ---
                if (isSummary && updatedNoteText.isEmpty()) {
                    etNote.setError(getString(R.string.error_summary_cannot_be_empty));
                    Toast.makeText(getContext(), R.string.error_summary_cannot_be_empty, Toast.LENGTH_SHORT).show();
                    return; // DO NOT DISMISS
                }

                // --- Save Action ---
                // Check if content actually changed before updating VM
                if (!updatedNoteText.equals(noteCardToEdit.getContent())) {
                    Log.d(TAG, "Saving updated content for note: " + noteCardToEdit.getTitle());
                    noteCardToEdit.setContent(updatedNoteText); // Update the local object first (optional)
                    if (isSummary) {
                        viewModel.updateSummary(updatedNoteText); // Update summary via ViewModel
                    } else {
                        viewModel.saveOtherNote(noteCardToEdit); // Update other note via ViewModel
                    }
                } else {
                    Log.d(TAG, "Content unchanged for note: " + noteCardToEdit.getTitle());
                }
                dialog.dismiss(); // SUCCESS or no change: Close dialog
            });
        });

        dialog.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        Log.d(TAG, "onDestroyView");
        // Release view references
        cardRecyclerView = null;
        noteCardAdapter = null; // Release adapter reference
        btnDeleteSession = null;
        btnSendSession = null;
//        progressBar = null;
    }
}