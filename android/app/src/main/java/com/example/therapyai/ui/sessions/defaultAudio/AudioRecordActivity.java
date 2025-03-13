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
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.utils.HIPAAKeyManager;

import java.io.File;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.crypto.SecretKey;

public class AudioRecordActivity extends AppCompatActivity {

    private static final String TAG = "AudioRecordActivity";
    private static final int REQUEST_RECORD_AUDIO_PERMISSION = 101;

    private AudioVisualizerView waveView;
    private Button btnStart, btnPauseResume, btnStop, btnAddNote;
    private RecyclerView rvNotes;
    private List<NoteCard> noteCards = new ArrayList<>();
    private NoteCardAdapter noteCardAdapter;

    private RecordingService recordingService;
    private boolean isBound = false;

    // HIPAA encryption key for this session
    private SecretKey sessionKey;

    // For consent & note timestamping
    private long recordingStartTime = 0; // in elapsed realtime milliseconds

    private TextView timerTextView;
    private Handler timerHandler = new Handler();
    private Runnable timerRunnable;
    private long elapsedTimeMillis = 0;

    private View recordingIndicator;
    private TextView recordingStatusText;
    private Handler blinkHandler = new Handler();
    private Runnable blinkRunnable;
    private boolean isRecording = false;
    private String currentRecordingPath;


    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, android.os.IBinder iBinder) {
            Log.d(TAG, "Service connecting");
            RecordingService.LocalBinder binder = (RecordingService.LocalBinder) iBinder;
            recordingService = binder.getService();
            isBound = true;
            Log.d(TAG, "Service connected");

            // Enable the start button now that the service is bound.
            btnStart.setEnabled(true);
            recordingService.setAmplitudeListener(amplitude ->
                    runOnUiThread(() -> waveView.updateAmplitude(amplitude))
            );
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            isBound = false;
            recordingService = null;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio_record);

        // Initialize views
        initViews();
        checkAudioPermission();
        setupNotesRecyclerView();
        setupBackPressHandler();
        setupButtonListeners();

        // Generate an AES key for this session (using HIPAAKeyManager)
        try {
            sessionKey = HIPAAKeyManager.getOrCreateKey(); // TODO: use to verify in record functions later
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to generate encryption key", Toast.LENGTH_LONG).show();
            finish();
        }

        btnStart.setEnabled(false);

        // Bind/start the recording service
        Intent intent = new Intent(this, RecordingService.class);
        startService(intent); // keep service alive
        bindService(intent, serviceConnection, BIND_AUTO_CREATE);

    }

    private void initViews() {
        waveView = findViewById(R.id.waveView);
        btnStart = findViewById(R.id.btnStart);
        btnPauseResume = findViewById(R.id.btnPauseResume);
        btnStop = findViewById(R.id.btnStop);
        btnAddNote = findViewById(R.id.btnAddNote);
        timerTextView = findViewById(R.id.timerTextView);
        recordingIndicator = findViewById(R.id.recordingIndicator);
        recordingStatusText = findViewById(R.id.recordingStatusText);

        rvNotes = findViewById(R.id.rvNotes);
    }

    private void setupNotesRecyclerView() {
        // Only setup if RecyclerView exists
        if (rvNotes != null) {
            noteCardAdapter = new NoteCardAdapter(noteCards, this::showEditNoteDialog);
            rvNotes.setLayoutManager(new LinearLayoutManager(this));
            rvNotes.setAdapter(noteCardAdapter);
        }
    }

    private void showAddNoteDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        CheckBox cbTimestamp = dialogView.findViewById(R.id.cbTimestamp);

        // Default to checked for timestamp in recording mode
        cbTimestamp.setChecked(true);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add Note")
                .setView(dialogView)
                .setPositiveButton("Save", (dialogInterface, i) -> {
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                        if (cbTimestamp.isChecked()) {
                            // Calculate timestamp relative to recording start
                            long elapsedMs = System.currentTimeMillis() - recordingStartTime;
                            int elapsedSec = (int) (elapsedMs / 1000);
                            String timestamp = String.format(Locale.getDefault(),
                                    "%02d:%02d", elapsedSec / 60, elapsedSec % 60);

                            // This is a new note
                            noteCards.add(new NoteCard(
                                    "Note [" + timestamp + "]",
                                    timestamp,
                                    noteText,
                                    noteCards.size()));

                        } else {
                            noteCards.add(new NoteCard(
                                    "Note",
                                    "",
                                    noteText,
                                    noteCards.size()));

                        }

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



//    private void showEditNoteDialog(NoteCard noteCard) {
//        showNoteDialog(noteCard.getTitle(), noteCard.getContent());
//    }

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

    private void setupButtonListeners() {
        btnStart.setOnClickListener(v -> startRecording());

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


    private void startRecording(){
        checkAudioPermission();
        Log.d(TAG, "startRecording: recording service is null: " + (recordingService == null));
        Log.d(TAG, "startRecording: isRecording: " + isRecording);


        if (recordingService != null && !isRecording) {
            showConsentDialog();
        }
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
                .setTitle("Instructions & Patient Consent")
                .setMessage("At the beginning of the recording, Please follow the instructions below:\n\n" +
                        "1 - Be sure to be the first to speak when the recording starts.\n\n" +
                        "2 - Ask the patient to state their name, today's date, and confirm consent for recording.\n\n" +
                        "Tap 'Begin Recording' when ready and follow the instructions.")
                .setPositiveButton("Begin Recording", (dialogInterface, which) -> {
                    if (isBound) {
                        btnStart.setEnabled(false);
                        btnPauseResume.setEnabled(true);
                        btnStop.setEnabled(true);
                        btnAddNote.setEnabled(true);

                        recordingService.startRecording();
                        isRecording = true;
                        recordingStartTime = System.currentTimeMillis();
                        startRecordingIndicator();
                        startTimer();

                    }
                })
                .setCancelable(false)
                .create();

        dialog.show();
    }

    // Show confirmation dialog when stopping the recording
    private void showStopConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Finish Session & Stop Recording")
                .setMessage("This will halt the session and stop recording.\n" +
                        "You will be moved to a final review section to send the session to be analyzed.\n\n" +
                        "Finish session and move to session submission?")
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

    private void goToSendActivity() {
        if (recordingService == null || recordingService.getRawRecordingFile() == null) {
            showErrorDialog("Recording failed", "No audio file was created.");
            return;
        }

//        // Combine all notes into a single string for backward compatibility
//        StringBuilder notesBuilder = new StringBuilder();
//        for (NoteCard card : noteCards) {
//            notesBuilder.append(card.stringHashCode()).append(":");
//        }

        Intent intent = new Intent(this, SendActivity.class);
        intent.putExtra("audioFilePath", recordingService.getRawRecordingFile().getAbsolutePath());
        intent.putExtra("notes", (ArrayList<NoteCard>) noteCards);
        startActivity(intent);
        finish(); // Close this activity
    }

    private void showErrorDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }


//    private void showNoteDialog(String title, String content) {
//        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
//        EditText etNote = dialogView.findViewById(R.id.etNote);
//        CheckBox cbTimestamp = dialogView.findViewById(R.id.cbTimestamp);
//
//        // Pre-fill with existing content if editing
//        etNote.setText(content);
//
//        // Default to checked for timestamp in recording mode
//        cbTimestamp.setChecked(true);
//
//        AlertDialog dialog = new AlertDialog.Builder(this)
//                .setTitle(content.isEmpty() ? "Add Note" : "Edit Note")
//                .setView(dialogView)
//                .setPositiveButton("Save", (dialogInterface, i) -> {
//                    String noteText = etNote.getText().toString().trim();
//                    if (!noteText.isEmpty()) {
//                        if (cbTimestamp.isChecked()) {
//                            // Calculate timestamp relative to recording start
//                            long elapsedMs = System.currentTimeMillis() - recordingStartTime;
//                            int elapsedSec = (int) (elapsedMs / 1000);
//                            String timestamp = String.format(Locale.getDefault(),
//                                    "%02d:%02d", elapsedSec / 60, elapsedSec % 60);
//
//                            if (title.isEmpty()) {
//                                // This is a new note
//                                noteCards.add(new NoteCard("Note [" + timestamp + "]", timestamp, noteText));
//                            } else {
//                                // We're editing an existing note
//                                for (int index = 0; index < noteCards.size(); index++) {
//                                    NoteCard card = noteCards.get(index);
//                                    if (card.getTitle().equals(title) && card.getContent().equals(content)) {
//                                        // Keep original title/timestamp when editing
//                                        noteCards.set(index, new NoteCard(title, null, noteText));
//                                        break;
//                                    }
//                                }
//                            }
//                        } else {
//                            if (title.isEmpty()) {
//                                // New note without timestamp
//                                noteCards.add(new NoteCard("Note", null, noteText));
//                            } else {
//                                // Editing existing note
//                                for (int index = 0; index < noteCards.size(); index++) {
//                                    NoteCard card = noteCards.get(index);
//                                    if (card.getTitle().equals(title) && card.getContent().equals(content)) {
//                                        noteCards.set(index, new NoteCard(title, null, noteText));
//                                        break;
//                                    }
//                                }
//                            }
//                        }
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
//    }
//
//    private void updateUIBasedOnRecordingState() {
//        if (isBound) {
//            if (recordingService.isRecording()) {
//                btnStart.setVisibility(View.GONE);
//                btnPauseResume.setVisibility(View.VISIBLE);
//                btnStop.setVisibility(View.VISIBLE);
//                if (btnAddNote != null) {
//                    btnAddNote.setVisibility(View.VISIBLE);
//                }
//
//                if (recordingService.isPaused()) {
//                    btnPauseResume.setText("Resume");
//                    recordingStatusText.setText("Status: Paused");
//                } else {
//                    btnPauseResume.setText("Pause");
//                    recordingStatusText.setText("Status: Recording");
//                }
//
//                currentRecordingPath = recordingService.getRawRecordingFile().getAbsolutePath();
//            } else {
//                btnStart.setVisibility(View.VISIBLE);
//                btnPauseResume.setVisibility(View.GONE);
//                btnStart.setVisibility(View.GONE);
//                if (btnAddNote != null) {
//                    btnAddNote.setVisibility(View.GONE);
//                }
//
//                recordingStatusText.setText("Status: Not Recording");
//            }
//        }
//    }

    private void setupBackPressHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isRecording) {
                    new AlertDialog.Builder(AudioRecordActivity.this)
                            .setTitle("Cancel Recording")
                            .setMessage("Are you sure you want to cancel? All recording data will be lost.")
                            .setPositiveButton("Yes", (dialog, which) -> {
                                if (recordingService != null) {
                                    recordingService.stopRecording();
                                }
                                finish();
                            })
                            .setNegativeButton("No", null)
                            .show();
                } else {
                    finish();
                }
            }
        });
    }


    // Utility: Format elapsed time (milliseconds) into mm:ss format.
    private String formatElapsedTime(long elapsedMillis) {
        long seconds = elapsedMillis / 1000;
        long minutes = seconds / 60;
        seconds = seconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }
}
