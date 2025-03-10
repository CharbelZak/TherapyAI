package com.example.therapyai.ui.sessions.defaultAudio;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.therapyai.R;
import com.example.therapyai.utils.HIPAAKeyManager;

import java.io.File;
import java.io.Serializable;
import java.util.ArrayList;

import javax.crypto.SecretKey;

public class AudioRecordActivity extends AppCompatActivity {

    private static final String TAG = "AudioRecordActivity";
    private static final int REQUEST_RECORD_AUDIO_PERMISSION = 101;

    private AudioVisualizerView waveView;
    private Button btnStart, btnPauseResume, btnStop, btnAddNote;
    private LinearLayout notesContainer; // Container to hold note cards

    private RecordingService recordingService;
    private boolean isBound = false;

    // HIPAA encryption key for this session
    private SecretKey sessionKey;

    // For consent & note timestamping
    private long recordingStartTime = 0; // in elapsed realtime milliseconds

    // List to hold notes taken during the session
    private ArrayList<Note> notesList = new ArrayList<>();

    private TextView timerTextView;
    private Handler timerHandler = new Handler();
    private Runnable timerRunnable;
    private long elapsedTimeMillis = 0;

    private View recordingIndicator;
    private TextView recordingStatusText;
    private Handler blinkHandler = new Handler();
    private Runnable blinkRunnable;

    // A simple serializable model to represent a note
    public static class Note implements Serializable {
        public String title;   // For timestamped notes, this is the elapsed time (or "Summary" for summary notes)
        public String content; // The note text

        public Note(String title, String content) {
            this.title = title;
            this.content = content;
        }
    }

    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, android.os.IBinder iBinder) {
            RecordingService.LocalBinder binder = (RecordingService.LocalBinder) iBinder;
            recordingService = binder.getService();
            isBound = true;
            recordingService.setAmplitudeListener(amplitude ->
                    runOnUiThread(() -> waveView.updateAmplitude(amplitude))
            );
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            isBound = false;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio_recording);

        waveView = findViewById(R.id.waveView);
        btnStart = findViewById(R.id.btnStart);
        btnPauseResume = findViewById(R.id.btnPauseResume);
        btnStop = findViewById(R.id.btnStop);
        btnAddNote = findViewById(R.id.btnAddNote);
        notesContainer = findViewById(R.id.notesContainer);
        timerTextView = findViewById(R.id.timerTextView);
        recordingIndicator = findViewById(R.id.recordingIndicator);
        recordingStatusText = findViewById(R.id.recordingStatusText);

        checkAudioPermission();

        // Generate an AES key for this session (using HIPAAKeyManager)
        try {
            sessionKey = HIPAAKeyManager.getOrCreateKey();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to generate encryption key", Toast.LENGTH_LONG).show();
            finish();
        }

        // Bind/start the recording service
        Intent intent = new Intent(this, RecordingService.class);
        startService(intent); // keep service alive
        bindService(intent, serviceConnection, BIND_AUTO_CREATE);

        // Set up button listeners

        btnStart.setOnClickListener(v -> {
            recordingService.startRecording();
            startRecordingIndicator();
            recordingStartTime = SystemClock.elapsedRealtime();
            startTimer();
            showConsentDialog();
        });

        btnPauseResume.setOnClickListener(v -> {
            if (!isBound) return;
            if (!recordingService.isPaused()) {
                recordingService.pauseRecording();
                btnPauseResume.setText("Resume");
                pauseTimer();
                pauseRecordingIndicator();
            } else {
                recordingService.resumeRecording();
                btnPauseResume.setText("Pause");
                resumeTimer();
                resumeRecordingIndicator();
            }
        });

        // When stop is pressed, confirm stop then transition to SendActivity
        btnStop.setOnClickListener(v -> {
            if (!isBound || !recordingService.isRecording()) return;
            showStopConfirmationDialog();
        });

        // Button to add a note during recording
        btnAddNote.setOnClickListener(v -> showAddNoteDialog());
    }

    private void startTimer() {
        elapsedTimeMillis = 0;
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                elapsedTimeMillis += 1000;
                timerTextView.setText(formatElapsedTime(elapsedTimeMillis));
                timerHandler.postDelayed(this, 1000);
            }
        };
        timerHandler.post(timerRunnable);
    }

    private void pauseTimer() {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
    }

    private void resumeTimer() {
        if (timerRunnable != null) {
            timerHandler.post(timerRunnable);
        }
    }

    private void stopTimer() {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
            timerRunnable = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isBound) {
            unbindService(serviceConnection);
            isBound = false;
        }
        stopTimer();
        stopRecordingIndicator();
        // Stop the service when activity is destroyed
        stopService(new Intent(this, RecordingService.class));
    }

    private void checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    REQUEST_RECORD_AUDIO_PERMISSION);
        }
    }

    private void startRecordingIndicator() {
        recordingIndicator.setVisibility(View.VISIBLE);
        recordingStatusText.setText("Recording");
        recordingStatusText.setTextColor(Color.RED);

        // Create blinking effect for recording indicator
        blinkRunnable = new Runnable() {
            boolean isVisible = true;

            @Override
            public void run() {
                isVisible = !isVisible;
                recordingIndicator.setAlpha(isVisible ? 1.0f : 0.3f);
                blinkHandler.postDelayed(this, 500); // Blink every 500ms
            }
        };
        blinkHandler.post(blinkRunnable);
    }


    private void pauseRecordingIndicator() {
        if (blinkRunnable != null) {
            blinkHandler.removeCallbacks(blinkRunnable);
        }
        recordingIndicator.setAlpha(0.5f);
        recordingStatusText.setText("Paused");
        recordingStatusText.setTextColor(Color.parseColor("#FF9800"));
    }

    private void resumeRecordingIndicator() {
        if (blinkRunnable != null) {
            blinkHandler.post(blinkRunnable);
        }
        recordingStatusText.setText("Recording");
        recordingStatusText.setTextColor(Color.RED);
    }

    private void stopRecordingIndicator() {
        if (blinkRunnable != null) {
            blinkHandler.removeCallbacks(blinkRunnable);
            blinkRunnable = null;
        }
        recordingIndicator.setVisibility(View.INVISIBLE);
        recordingStatusText.setText("Ready to Record");
        recordingStatusText.setTextColor(Color.parseColor("#757575"));

        // Reset the waveform
        waveView.resetWaveform();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO_PERMISSION) {
            if (!(grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED)) {
                Toast.makeText(this, "Recording permission required", Toast.LENGTH_LONG).show();
            }
        }
    }

    // Show a consent dialog before starting the recording
    private void showConsentDialog() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Patient Consent")
                .setMessage("Please ask the patient to state their name, today's date, and confirm consent for recording. Tap 'Begin Recording' once done.")
                .setPositiveButton("Begin Recording", (dialogInterface, which) -> {
                    if (isBound) {
                        btnStart.setEnabled(false);
                        btnPauseResume.setEnabled(true);
                        btnStop.setEnabled(true);
                        btnAddNote.setEnabled(true);

                    }
                })
                .setCancelable(false)
                .create();

        dialog.show();
    }

    // Show confirmation dialog when stopping the recording
    private void showStopConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Stop Recording")
                .setMessage("Are you sure you want to stop the recording?")
                .setPositiveButton("Yes", (dialog, which) -> {
                    if (isBound && recordingService.isRecording()) {
                        recordingService.stopRecording();
                        btnStart.setEnabled(true);
                        btnPauseResume.setEnabled(false);
                        btnPauseResume.setText("Pause");
                        btnStop.setEnabled(false);
                        btnAddNote.setEnabled(false);

                        // Stop the timer
                        stopTimer();

                        // Stop the recording indicator
                        stopRecordingIndicator();

                        // Transition to SendActivity with the recorded file path and notes list
                        goToSendActivity();
                    }
                })
                .setNegativeButton("No", null)
                .show();
    }

    // Transition to SendActivity, passing the audio file path and the list of notes.
    private void goToSendActivity() {
        File rawFile = recordingService.getRawRecordingFile();
        if (rawFile != null && rawFile.exists()) {
            Intent intent = new Intent(AudioRecordActivity.this, SendActivity.class);
            intent.putExtra("audioFilePath", rawFile.getAbsolutePath());
            // Pass notesList (must be serializable)
            intent.putExtra("notesList", notesList);
            startActivity(intent);
            finish();
        } else {
            Toast.makeText(this, "No recording file found", Toast.LENGTH_LONG).show();
        }
    }

    // Display a dialog to add a new note during the recording
    private void showAddNoteDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Add Note");

        // Inflate a custom view containing an EditText and a CheckBox
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        CheckBox cbTimestamp = dialogView.findViewById(R.id.cbTimestamp);
        builder.setView(dialogView);

        builder.setPositiveButton("Add", (dialog, which) -> {
            String noteText = etNote.getText().toString().trim();
            if (noteText.isEmpty()) {
                Toast.makeText(AudioRecordActivity.this, "Note cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }
            String title;
            if (cbTimestamp.isChecked() && recordingStartTime > 0) {
                long elapsed = SystemClock.elapsedRealtime() - recordingStartTime;
                title = formatElapsedTime(elapsed);
            } else {
                title = "Note";
            }
            Note note = new Note(title, noteText);
            addNote(note);
        });

        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    // Helper to add a note to the list and update UI (notes are added in order)
    private void addNote(Note note) {
        notesList.add(note);
        // Create a new note card view and add it to the container
        View noteCard = createNoteCard(note, notesList.size() - 1);
        notesContainer.addView(noteCard);
    }

    // Create a view representing a note card
    // index is the position in the notesList, used for editing reference.
    private View createNoteCard(Note note, int index) {
        // Inflate a simple layout for a note card (you need to create dialog_note_card.xml in your layouts)
        View cardView = LayoutInflater.from(this).inflate(R.layout.item_note_card, notesContainer, false);
        TextView tvTitle = cardView.findViewById(R.id.titleTextView);
        TextView tvContent = cardView.findViewById(R.id.descriptionTextView);
        Button btnEdit = cardView.findViewById(R.id.editButton);

        tvTitle.setText(note.title);
        tvContent.setText(note.content);

        // On edit, show an edit dialog
        btnEdit.setOnClickListener(v -> showEditNoteDialog(note, index));
        return cardView;
    }

    // Show a dialog to edit an existing note; also allow deletion.
    private void showEditNoteDialog(Note note, int index) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Edit Note");

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        CheckBox cbTimestamp = dialogView.findViewById(R.id.cbTimestamp);

        // Pre-fill the note text
        etNote.setText(note.content);
        // If the note title is not "Note" (or "Summary"), assume it’s a timestamp.
        cbTimestamp.setChecked(!note.title.equals("Note") && !note.title.equals("Summary"));

        builder.setView(dialogView);
        builder.setPositiveButton("Save", (dialog, which) -> {
            String updatedText = etNote.getText().toString().trim();
            if (updatedText.isEmpty()) {
                Toast.makeText(AudioRecordActivity.this, "Note cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }
            note.content = updatedText;
            if (cbTimestamp.isChecked() && recordingStartTime > 0) {
                // Update timestamp to current elapsed time
                long elapsed = SystemClock.elapsedRealtime() - recordingStartTime;
                note.title = formatElapsedTime(elapsed);
            } else if (!cbTimestamp.isChecked() && !note.title.equals("Summary")) {
                note.title = "Note";
            }
            // Refresh the notes container UI (for simplicity, rebuild all cards)
            refreshNotesUI();
        });
        builder.setNeutralButton("Delete", (dialog, which) -> {
            notesList.remove(index);
            refreshNotesUI();
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    // Rebuilds the entire notes container UI.
    private void refreshNotesUI() {
        notesContainer.removeAllViews();
        for (int i = 0; i < notesList.size(); i++) {
            View noteCard = createNoteCard(notesList.get(i), i);
            notesContainer.addView(noteCard);
        }
    }

    // Utility: Format elapsed time (milliseconds) into mm:ss format.
    private String formatElapsedTime(long elapsedMillis) {
        long seconds = elapsedMillis / 1000;
        long minutes = seconds / 60;
        seconds = seconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }
}
