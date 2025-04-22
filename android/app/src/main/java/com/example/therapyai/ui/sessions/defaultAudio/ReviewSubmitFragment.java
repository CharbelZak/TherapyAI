package com.example.therapyai.ui.sessions.defaultAudio;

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
import com.example.therapyai.ui.adapters.NoteCardAdapter; // Use your existing adapter
import com.example.therapyai.ui.viewmodels.SendViewModel;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class ReviewSubmitFragment extends Fragment {

    private static final String TAG = "ReviewSubmitFragment";
    private SendViewModel viewModel;
    private RecyclerView cardRecyclerView;
    private NoteCardAdapter noteCardAdapter;
    private MaterialButton btnDeleteSession;
    private MaterialButton btnSendSession;
    private ProgressBar progressBar;

    public static ReviewSubmitFragment newInstance() {
        return new ReviewSubmitFragment();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(SendViewModel.class);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_review_submit, container, false);
        initializeViews(view);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setupRecyclerView();
        setupButtonListeners();
        setupViewModelObservers();
    }

    private void initializeViews(View view) {
        cardRecyclerView = view.findViewById(R.id.cardRecyclerView_review);
        btnDeleteSession = view.findViewById(R.id.btnDeleteSession_review);
        btnSendSession = view.findViewById(R.id.btnSendSession_review);
        progressBar = view.findViewById(R.id.progressBar_review);
    }

    private void setupRecyclerView() {
        // Initialize adapter with empty list initially, it will be updated by LiveData
        noteCardAdapter = new NoteCardAdapter(new ArrayList<>(), this::showEditNoteDialog);
        cardRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        cardRecyclerView.setAdapter(noteCardAdapter);
    }

    private void setupButtonListeners() {
        btnDeleteSession.setOnClickListener(v -> viewModel.deleteSession()); // Trigger delete via VM
        btnSendSession.setOnClickListener(v -> viewModel.submitSession());   // Trigger submit via VM
    }

    private void setupViewModelObservers() {
        // Observe combined notes
        viewModel.combinedNotes.observe(getViewLifecycleOwner(), notes -> {
            Log.d(TAG, "Observed combined notes update. Count: " + (notes != null ? notes.size() : 0));
            if (notes != null) {
                noteCardAdapter.updateNotes(notes); // Add an update method to adapter
            }
        });

        // Observe loading state
        viewModel.isLoading.observe(getViewLifecycleOwner(), isLoading -> {
            progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            btnDeleteSession.setEnabled(!isLoading);
            btnSendSession.setEnabled(!isLoading);
            cardRecyclerView.setEnabled(!isLoading); // Maybe disable RV interaction during load
        });
    }

    // --- Edit Note Dialog (Adapted for Fragment) ---
    private void showEditNoteDialog(NoteCard noteCardToEdit) {
        if (getContext() == null) return; // Guard against detached fragment

        List<NoteCard> currentNotes = noteCardAdapter.getCurrentNotes(); // Need method in adapter to get list
        int currentAdapterPosition = currentNotes.indexOf(noteCardToEdit);
        if (currentAdapterPosition == -1) {
            Log.e(TAG, "Could not find note to edit in adapter's list.");
            Toast.makeText(getContext(), "Error finding note.", Toast.LENGTH_SHORT).show();
            return;
        }
        final int adapterPos = currentAdapterPosition; // Use final var for lambda

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE); // Hide timestamp checkbox
        etNote.setText(noteCardToEdit.getContent());

        String dialogTitle = getString(R.string.dialog_title_edit_note) + " (" + noteCardToEdit.getTitle() + ")";
        boolean isSummary = "Summary".equals(noteCardToEdit.getTitle());

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(dialogTitle)
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, null) // Override below
                .setNegativeButton(R.string.button_cancel, null)
                // --- Conditionally add Delete button ---
                .setNeutralButton(isSummary ? null : getString(R.string.button_delete) ,
                        isSummary ? null : (dialogInterface, i) -> {
                            // Use ViewModel to delete non-summary notes
                            viewModel.deleteOtherNote(noteCardToEdit);
                        })
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String updatedNoteText = etNote.getText().toString().trim();

                // --- Validation for Summary ---
                if (isSummary && updatedNoteText.isEmpty()) {
                    etNote.setError(getString(R.string.error_summary_cannot_be_empty));
                    Toast.makeText(getContext(), R.string.error_summary_cannot_be_empty, Toast.LENGTH_SHORT).show();
                    return; // DO NOT DISMISS
                }
                // --- End Validation ---

                // --- Save Action ---
                if (!updatedNoteText.equals(noteCardToEdit.getContent())) {
                    noteCardToEdit.setContent(updatedNoteText);
                    if (isSummary) {
                        // Update summary via ViewModel
                        viewModel.updateSummary(updatedNoteText);
                    } else {
                        // Update other note via ViewModel
                        viewModel.saveOtherNote(noteCardToEdit);
                    }
                }
                dialog.dismiss(); // SUCCESS or no change: Close dialog
            });

            // Hide delete button physically if needed
            if (isSummary && dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
            }
        });

        dialog.show();
    }
}