package com.example.therapyai.ui.sessions.defaultAudio;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.local.models.RecordingData;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SendActivity extends AppCompatActivity {
    private String audioFilePath;
    private List<NoteCard> noteCards = new ArrayList<>();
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

        audioFilePath = getIntent().getStringExtra("audioFilePath");
        if (getIntent().hasExtra("notes")) {
//            Toast.makeText(this, "Note cards exist", Toast.LENGTH_SHORT).show();
            ArrayList<NoteCard> receivedNoteCards =
                    (ArrayList<NoteCard>) getIntent().getSerializableExtra("notes");
            if (receivedNoteCards != null && !receivedNoteCards.isEmpty()) {
//                Toast.makeText(this, "Note cards exist and are not empty", Toast.LENGTH_SHORT).show();
                noteCards.addAll(receivedNoteCards);
            }
        }

        // Initialize views
        initializeViews();

        // Setup recycler view
        setupRecyclerView();


        // Set up button listeners
        setupButtonListeners();

        // Handle back button press
        setupBackPressHandler();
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
        btnAddSummary.setOnClickListener(v -> {
            // Check if a summary already exists
            boolean summaryExists = false;
            if (noteCards.get(noteCards.size()-1).getTitle().equals("Summary")) {
                summaryExists = true;
                showEditNoteDialog(noteCards.get(noteCards.size()-1));
            }

            if (!summaryExists) {
                showAddNoteDialog();
            }
        });

        btnDeleteSession.setOnClickListener(v -> showDeleteConfirmationDialog());

        btnSendSession.setOnClickListener(v -> showSubmitConfirmationDialog());
    }

    private void setupBackPressHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                new AlertDialog.Builder(SendActivity.this)
                        .setTitle("Cancel Session")
                        .setMessage("Are you sure you want to cancel? All session data will be lost.")
                        .setPositiveButton("Yes", (dialog, which) -> {
                            cleanupAndFinish();
                        })
                        .setNegativeButton("No", null)
                        .show();
            }
        });
    }

    private void showAddNoteDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add Note")
                .setView(dialogView)
                .setPositiveButton("Save", (dialogInterface, i) -> {
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                            noteCards.add(new NoteCard(
                                    "Summary",
                                    "",
                                    noteText,
                                    noteCards.size()));



                        // Update the RecyclerView
                        if (noteCardAdapter != null) {
                            noteCardAdapter.notifyDataSetChanged();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();

        dialog.show();

    }

    private void showEditNoteDialog(NoteCard noteCard) {
        String title = noteCard.getTitle();
        String content = noteCard.getContent();
        String timestamp = noteCard.getTimestamp();
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);

        // Pre-fill with existing content
        etNote.setText(content);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Edit Note")
                .setView(dialogView)
                .setPositiveButton("Save", (dialogInterface, i) -> {
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                        // We're editing an existing note
                        noteCards.set(noteCard.getIndex(), new NoteCard(
                                title,
                                timestamp,
                                noteText,
                                noteCard.getIndex()));


                        // Update the RecyclerView
                        if (noteCardAdapter != null) {
                            noteCardAdapter.notifyDataSetChanged();
                        }
                    }
                })
                .setNeutralButton("Delete", (dialogInterface, i) -> {
                    // Remove by index
                    noteCards.remove(noteCard.getIndex());

                    for(int idx = 0; idx < noteCards.size(); idx++) {
                        noteCards.get(idx).setIndex(idx);
                    }

                    // Update the RecyclerView
                    if (noteCardAdapter != null) {
                        noteCardAdapter.notifyDataSetChanged();
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();

        dialog.show();
    }

    private void showDeleteConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Delete Session")
                .setMessage("Are you sure you want to delete this session? All data will be permanently lost.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    cleanupAndFinish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSubmitConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Submit Session")
                .setMessage("Are you ready to submit this session?")
                .setPositiveButton("Submit", (dialog, which) -> {
                    uploadData();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void uploadData() {
        // Show progress
        progressBar.setVisibility(View.VISIBLE);
        btnSendSession.setEnabled(false);
        btnDeleteSession.setEnabled(false);
        btnAddSummary.setEnabled(false);

        // Combine all notes into a single string
        StringBuilder notesBuilder = new StringBuilder();
        String summary = "";

        for (NoteCard card : noteCards) {
            if (card.getTitle().equals("Summary")) {
                summary = card.getContent();
            } else {
                notesBuilder.append(card.getTitle()).append(":\n");
                notesBuilder.append(card.getContent()).append("\n\n");
            }
        }

        // Create data object
        RecordingData data = new RecordingData(
                audioFilePath,
                notesBuilder.toString().trim(),
                summary
        );

        // TODO: Simulated upload, need to replace later with repo call
        new Thread(() -> {
            // Simulate network delay
            try {
                Thread.sleep(2000);

                // Upload successful
                runOnUiThread(() -> {
                    showSuccessDialog();
                });
            } catch (InterruptedException e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    showErrorDialog();
                    progressBar.setVisibility(View.GONE);
                    btnSendSession.setEnabled(true);
                    btnDeleteSession.setEnabled(true);
                    btnAddSummary.setEnabled(true);
                });
            }
        }).start();
    }

    private void showSuccessDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Success")
                .setMessage("Your session has been submitted successfully.")
                .setPositiveButton("OK", (dialog, which) -> {
                    cleanupAndFinish();
                })
                .setCancelable(false)
                .show();
    }

    private void showErrorDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Error")
                .setMessage("Failed to upload session. Please try again.")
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