package com.example.therapyai.ui.sessions.defaultAudio;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R; // Ensure this path is correct
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.local.models.RecordingData;
import com.example.therapyai.ui.adapters.NoteCardAdapter;
import com.example.therapyai.ui.viewmodels.AudioVisualizerView;
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.HIPAAKeyManager;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.SecretKey;

public class AudioRecordActivity extends AppCompatActivity {

    private static final String TAG = "AudioRecordActivity";
    private static final int REQUEST_RECORD_AUDIO_PERMISSION = 101;

    // UI Elements
    private AudioVisualizerView waveView;
    private MaterialButton btnStart, btnPauseResume, btnStop, btnAddNote;
    private RecyclerView rvNotes;
    private TextView timerTextView;
    private View recordingIndicator;
    private TextView recordingStatusText;

    // Data & Adapters
    private ArrayList<NoteCard> noteCards = new ArrayList<>();
    private NoteCardAdapter noteCardAdapter;

    // Service Binding
    private RecordingService recordingService;
    private boolean isBound = false;
    private boolean sessionFinishedOrCancelled = false;

    // Security & State
    private SecretKey sessionKey;
    private @ColorInt int themedTextColorSecondary;

    // UI Update Handlers
    private Handler uiUpdateHandler = new Handler(Looper.getMainLooper());
    private Runnable uiUpdateRunnable;
    private static final long UI_UPDATE_INTERVAL = 500; // ms

    private Handler blinkHandler = new Handler(Looper.getMainLooper());
    private Runnable blinkRunnable;

    private ExecutorService executorService = Executors.newSingleThreadExecutor();


    // --- Lifecycle Methods ---

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio_record);
        Log.d(TAG, "onCreate");

        initViews();
        setupNotesRecyclerView();
        setupBackPressHandler();
        setupButtonListeners();
        loadThemeColors();

        // Key generation must succeed
        try {
            sessionKey = HIPAAKeyManager.getOrCreateKey();
        } catch (Exception e) {
            Log.e(TAG, "FATAL: Failed to get/create encryption key", e);
            Toast.makeText(this, "Security Initialization Failed. Cannot continue.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        updateUiBasedOnServiceState();

        Intent serviceIntent = new Intent(this, RecordingService.class);
        startAndBindService(serviceIntent);

        checkAudioPermission();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Log.d(TAG, "onStart");
        startUiUpdates();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.d(TAG, "onResume");
        updateUiBasedOnServiceState();
        startUiUpdates();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Log.d(TAG, "onPause");
        stopUiUpdates();
    }

    @Override
    protected void onStop() {
        super.onStop();
        Log.d(TAG, "onStop");
        stopUiUpdates();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy. sessionFinishedOrCancelled = " + sessionFinishedOrCancelled);

        // Clean up handlers
        stopUiUpdates();
        uiUpdateHandler.removeCallbacksAndMessages(null);
        blinkHandler.removeCallbacksAndMessages(null);
        executorService.shutdown(); // Shutdown executor

        // If bound to the service...
        if (isBound && recordingService != null) {
            // Check if the session was *not* explicitly stopped by the user (finish/cancel)
            if (!sessionFinishedOrCancelled && recordingService.isRecording()) {
                Log.w(TAG, "onDestroy: Session was active but not finished/cancelled by user. Stopping service and attempting cleanup.");
                File rawFile = recordingService.getRawRecordingFile();
                recordingService.stopRecordingAndForeground();

                if (rawFile != null && rawFile.exists()) {
                    Log.w(TAG, "onDestroy: Attempting secure delete of orphaned raw file: " + rawFile.getAbsolutePath());
                    new Thread(() -> AESUtil.secureDelete(rawFile)).start();
                }
            }
            // Detach listener and unbind
            recordingService.setAmplitudeListener(null);
            try {
                unbindService(serviceConnection);
                Log.d(TAG, "Unbound service in onDestroy.");
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Error unbinding service in onDestroy: " + e.getMessage());
            }
        } else {
            Log.d(TAG,"onDestroy: Service not bound or null.");
        }

        isBound = false;
        recordingService = null;
        Log.d(TAG, "onDestroy finished.");
    }

    // --- Initialization ---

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
        noteCardAdapter = new NoteCardAdapter(noteCards, this::showEditNoteDialog);
        rvNotes.setLayoutManager(new LinearLayoutManager(this));
        rvNotes.setAdapter(noteCardAdapter);
    }

    private void loadThemeColors() {
        TypedValue typedValue = new TypedValue();
        Resources.Theme theme = this.getTheme();
        if (!theme.resolveAttribute(android.R.attr.textColorSecondary, typedValue, true)) {
            theme.resolveAttribute(R.attr.colorOnPrimaryBackground, typedValue, true); // Try another common one
        }
        themedTextColorSecondary = typedValue.data;
    }

    private void startAndBindService(Intent serviceIntent) {
        boolean didBind = false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
            didBind = bindService(serviceIntent, serviceConnection, BIND_AUTO_CREATE);
        } catch (Exception e) {
            Log.e(TAG, "Failed to start or bind service", e);
            Toast.makeText(this, "Error initializing recording service.", Toast.LENGTH_LONG).show();
            finish(); // Cannot proceed
            return;
        }

        if (!didBind) {
            Log.e(TAG, "bindService returned false. Service connection failed.");
            Toast.makeText(this, "Failed to connect to recording service.", Toast.LENGTH_LONG).show();
            finish(); // Cannot proceed
        } else {
            Log.d(TAG,"Successfully requested service start and bind.");
        }
    }

    // --- Service Connection ---
    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            Log.i(TAG, "RecordingService connected");
            RecordingService.LocalBinder binder = (RecordingService.LocalBinder) iBinder;
            recordingService = binder.getService();
            isBound = true;

            recordingService.setAmplitudeListener(amplitude -> {
                if (waveView != null) {
                    runOnUiThread(() -> waveView.updateAmplitude(amplitude));
                }
            });

            updateUiBasedOnServiceState();
            startUiUpdates();
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            Log.w(TAG, "RecordingService disconnected unexpectedly!");
            isBound = false;
            recordingService = null;
            stopUiUpdates();
            updateUiBasedOnServiceState();
            Toast.makeText(AudioRecordActivity.this, R.string.toast_service_disconnected, Toast.LENGTH_LONG).show();
            // TODO: Consider how to recover or inform user if this happens mid-recording
        }
    };


    // --- UI Update Logic ---

    private void startUiUpdates() {
        stopUiUpdates();
        if (!isBound) return;
        Log.d(TAG, "Starting UI update polling.");
        uiUpdateRunnable = new Runnable() {
            @Override
            public void run() {
                if (isBound) {
                    updateUiBasedOnServiceState();
                    if (recordingService != null && recordingService.isRecording()) {
                        uiUpdateHandler.postDelayed(this, UI_UPDATE_INTERVAL);
                    } else {
                        stopUiUpdates();
                    }
                } else {
                    stopUiUpdates();
                }
            }
        };
        uiUpdateHandler.post(uiUpdateRunnable);
    }

    private void stopUiUpdates() {
        if (uiUpdateRunnable != null) {
            Log.d(TAG, "Stopping UI update polling.");
            uiUpdateHandler.removeCallbacks(uiUpdateRunnable);
            uiUpdateRunnable = null;
        }
    }

    private void updateUiBasedOnServiceState() {
        boolean serviceBound = isBound && recordingService != null;
        boolean sessionRunning = serviceBound && recordingService.isRecording();
        boolean sessionPaused = serviceBound && recordingService.isPaused();
        long currentElapsedTime = serviceBound ? recordingService.getElapsedTimeMillis() : 0;
        boolean hasPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;

        timerTextView.setText(formatElapsedTime(currentElapsedTime));

        // --- Visibility Control ---
        if (sessionRunning) {
            btnStart.setVisibility(View.GONE);
            btnPauseResume.setVisibility(View.VISIBLE);
            btnStop.setVisibility(View.VISIBLE);
        } else {
            // Not running (Ready or Service disconnected)
            btnStart.setVisibility(View.VISIBLE);
            btnPauseResume.setVisibility(View.GONE); // Hide when not running
            btnStop.setVisibility(View.GONE);      // Hide when not running
        }

        // --- Enable/Disable Control ---
        btnStart.setEnabled(!sessionRunning && serviceBound && hasPermission);
        btnPauseResume.setEnabled(sessionRunning); // Visibility handles the initial state
        btnStop.setEnabled(sessionRunning);        // Visibility handles the initial state
        btnAddNote.setEnabled(sessionRunning);     // Can add notes if running or paused

        // --- Button Text/Icon & Indicator ---
        if (sessionRunning) {
            if (sessionPaused) {
                btnPauseResume.setText(R.string.button_resume);
                btnPauseResume.setIconResource(R.drawable.ic_play); // Ensure you have this drawable
                pauseRecordingIndicator();
            } else {
                btnPauseResume.setText(R.string.button_pause);
                btnPauseResume.setIconResource(R.drawable.baseline_paused_24);
                resumeRecordingIndicator(); // This handles text/color too via startRecordingIndicator
            }
        } else { // Not running
            // Reset pause/resume button appearance for when it becomes visible again
            btnPauseResume.setText(R.string.button_pause);
            btnPauseResume.setIconResource(R.drawable.baseline_paused_24);
            stopRecordingIndicator(); // Show ready indicator
            waveView.resetWaveform();
            // Ensure timer is 00:00 when stopped and reset
            if (currentElapsedTime == 0) timerTextView.setText(formatElapsedTime(0));
        }

        // --- Status Text ---
        if (!serviceBound) {
            recordingStatusText.setText(R.string.status_service_connecting);
            recordingStatusText.setTextColor(themedTextColorSecondary);
            stopRecordingIndicator(); // Ensure indicator is off
        } else if (!sessionRunning) {
            recordingStatusText.setText(R.string.status_ready_to_record);
            recordingStatusText.setTextColor(themedTextColorSecondary);
            stopRecordingIndicator(); // Ensure indicator is off
        }
        // Note: The recording/paused status text is handled within the indicator methods
    }

//    private void updateUiBasedOnServiceState() {
//        boolean sessionRunning = false;
//        boolean sessionPaused = false;
//        long currentElapsedTime = 0;
//
//        if (isBound && recordingService != null) {
//            sessionRunning = recordingService.isRecording();
//            sessionPaused = recordingService.isPaused();
//            currentElapsedTime = recordingService.getElapsedTimeMillis();
//        }
//
//        timerTextView.setText(formatElapsedTime(currentElapsedTime));
//
//        boolean canStart = !sessionRunning && isBound && (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED);
//        btnStart.setEnabled(canStart);
//        btnPauseResume.setEnabled(sessionRunning);
//        btnStop.setEnabled(sessionRunning);
//        btnAddNote.setEnabled(sessionRunning);
//
//        if (sessionRunning) {
//            if (sessionPaused) {
//                btnPauseResume.setText(R.string.button_resume);
//                btnPauseResume.setIconResource(R.drawable.ic_play);
//                pauseRecordingIndicator();
//            } else {
//                btnPauseResume.setText(R.string.button_pause);
//                btnPauseResume.setIconResource(R.drawable.baseline_paused_24);
//                resumeRecordingIndicator();
//            }
//        } else { // Not running (Ready or Disconnected)
//            btnPauseResume.setText(R.string.button_pause);
//            btnPauseResume.setIconResource(R.drawable.baseline_paused_24);
//            stopRecordingIndicator(); // Show ready indicator
//            waveView.resetWaveform();
//            // Ensure timer is 00:00 when not running
//            if (currentElapsedTime == 0) timerTextView.setText(formatElapsedTime(0));
//        }
//
//        // Update Status Text (Handle disconnected case)
//        if (!isBound) {
//            recordingStatusText.setText(R.string.status_service_connecting);
//            recordingStatusText.setTextColor(themedTextColorSecondary);
//        } else if (!sessionRunning) {
//            recordingStatusText.setText(R.string.status_ready_to_record);
//            recordingStatusText.setTextColor(themedTextColorSecondary);
//        }
//    }


    // --- Recording Control Logic ---

    private void setupButtonListeners() {
        btnStart.setOnClickListener(v -> attemptStartRecording());
        btnPauseResume.setOnClickListener(v -> togglePauseResume());
        btnStop.setOnClickListener(v -> confirmStopRecording());
        btnAddNote.setOnClickListener(v -> showAddNoteDialog());
    }

    private void attemptStartRecording() {
        if (!isBound || recordingService == null) {
            Toast.makeText(this, R.string.toast_service_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        if (recordingService.isRecording()) { // Check service state
            Log.w(TAG, "Start attempt ignored: Service is already recording.");
            return;
        }
        // Check permission before showing consent
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            showConsentDialog(); // -> startActualRecording on positive
        } else {
            checkAudioPermission();
        }
    }

    // Called after consent granted
    private void startActualRecording() {
        if (!isBound || recordingService == null) {
            Log.e(TAG, "Cannot start recording, service not bound.");
            Toast.makeText(this, R.string.toast_recording_start_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            recordingService.startRecording();
            sessionFinishedOrCancelled = false;
            updateUiBasedOnServiceState();
            startUiUpdates();
            Log.i(TAG, "Start recording command sent to service.");
        } catch (IOException e) {
            Log.e(TAG, "Error starting recording via service", e);
            Toast.makeText(this, R.string.toast_recording_start_failed + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
            updateUiBasedOnServiceState(); // Revert UI if start failed
        }
    }

    private void togglePauseResume() {
        if (!isBound || recordingService == null || !recordingService.isRecording()) return;
        if (recordingService.isPaused()) {
            recordingService.resumeRecording();
        } else {
            recordingService.pauseRecording();
        }
        updateUiBasedOnServiceState(); // Force UI update
    }

    private void confirmStopRecording() {
        if (!isBound || recordingService == null || !recordingService.isRecording()) return;
        stopUiUpdates();
        showStopConfirmationDialog(); // -> stopActualRecordingAndProceed on positive
    }


    private void stopActualRecordingAndProceed() {
        if (!isBound || recordingService == null) {
            Log.e(TAG,"Cannot stop recording, service not bound.");
            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_service_unavailable_stop));
            startUiUpdates();
            return;
        }

        File rawFile = recordingService.getRawRecordingFile();
        long finalElapsedTime = recordingService.getElapsedTimeMillis();

        // Tell service to stop recording AND foreground state
        recordingService.stopRecordingAndForeground();
        sessionFinishedOrCancelled = true; // Mark session as finished normally

        timerTextView.setText(formatElapsedTime(finalElapsedTime));
        updateUiBasedOnServiceState(); // Reflect stopped state

        if (rawFile != null && rawFile.exists() && rawFile.length() > 100) { // Check size basic sanity
            Log.i(TAG,"Recording stopped. Proceeding to SendActivity.");
            goToSendActivity(rawFile.getAbsolutePath());
        } else {
            Log.e(TAG, "Stop recording: No valid audio file found or file too small. Path: " + (rawFile != null ? rawFile.getAbsolutePath() : "null"));
            showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_no_audio_file));
            noteCards.clear();
            noteCardAdapter.notifyDataSetChanged();
            updateUiBasedOnServiceState(); // Reset UI
        }
    }

    // --- Cancellation Logic ---

    private void setupBackPressHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                boolean isSessionRunning = isBound && recordingService != null && recordingService.isRecording();

                if (isSessionRunning) {
                    stopUiUpdates(); // Pause UI polling
                    showCancelConfirmationDialog(); // -> cancelRecordingAndCleanup on positive
                } else {
                    Log.d(TAG, "Back press: No active recording, finishing normally.");
                    setEnabled(false); // Allow default back press
                    finish(); // Let onDestroy handle unbind
                }
            }
        });
    }

    private void showCancelConfirmationDialog(){
        new AlertDialog.Builder(AudioRecordActivity.this)
                .setTitle(R.string.dialog_title_cancel_recording)
                .setMessage(R.string.dialog_message_cancel_recording)
                .setPositiveButton(R.string.button_yes_cancel, (dialog, which) -> {
                    cancelRecordingAndCleanup(); // Stop service, delete file
                    // No need to disable callback, finish will trigger onDestroy
                    finish(); // Finish the activity
                })
                .setNegativeButton(R.string.button_no_keep_recording, (dialog, which) -> {
                    startUiUpdates(); // Resume UI polling if they don't cancel
                })
                .setOnCancelListener(dialog -> startUiUpdates()) // Also resume if dialog dismissed
                .show();
    }

    private void cancelRecordingAndCleanup() {
        Log.d(TAG, "User confirmed cancellation. Cleaning up...");
        sessionFinishedOrCancelled = true; // Mark as explicitly cancelled
        if (isBound && recordingService != null) {
            File rawFile = recordingService.getRawRecordingFile();
            recordingService.stopRecordingAndForeground(); // Tell service to stop

            if (rawFile != null && rawFile.exists()) {
                Log.d(TAG, "Securely deleting raw file on cancel: " + rawFile.getAbsolutePath());
                executorService.submit(() -> {
                    AESUtil.secureDelete(rawFile);
                    Log.d(TAG, "Background secure delete finished for cancelled file.");
                });
            }
        }
        // UI state doesn't matter as we are finishing
    }


    // --- Permissions ---

    private void checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    REQUEST_RECORD_AUDIO_PERMISSION);
        } else {
            // Permission exists, update UI state (might enable Start button)
            updateUiBasedOnServiceState();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.i(TAG, "RECORD_AUDIO permission granted.");
                updateUiBasedOnServiceState(); // Update UI (may enable Start)
            } else {
                Log.w(TAG, "RECORD_AUDIO permission denied.");
                Toast.makeText(this, R.string.toast_permission_denied, Toast.LENGTH_LONG).show();
                updateUiBasedOnServiceState(); // Update UI (Start should be disabled)
                // Consider showing a rationale dialog if permission is permanently denied
            }
        }
    }

    // --- Dialogs (Consent, Stop Confirmation, Error) ---

    private void showConsentDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_consent)
                .setMessage(R.string.dialog_message_consent)
                .setPositiveButton(R.string.button_begin_recording, (dialogInterface, which) -> {
                    startActualRecording(); // Start after consent
                })
                .setNegativeButton(R.string.button_cancel, null)
                .setCancelable(false) // Don't allow dismissing without choosing
                .show();
    }

    private void showStopConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_finish_session)
                .setMessage(R.string.dialog_message_finish_session)
                .setPositiveButton(R.string.button_yes_finish, (dialog, which) -> {
                    stopActualRecordingAndProceed(); // Stop and navigate
                })
                .setNegativeButton(R.string.button_no_cancel, (dialog, which) -> {
                    startUiUpdates(); // Resume UI polling if they cancel stop
                })
                .setOnCancelListener(dialog -> startUiUpdates()) // Also resume if dismissed
                .show();
    }

    private void showErrorDialog(String title, String message) {
        // Ensure dialog runs on UI thread if called from background potentially
        runOnUiThread(() -> {
            if (!isFinishing()) { // Prevent crash if activity is closing
                new AlertDialog.Builder(this)
                        .setTitle(title)
                        .setMessage(message)
                        .setPositiveButton(R.string.button_ok, null)
                        .show();
            }
        });
    }

    // --- Navigation ---

    private void goToSendActivity(String audioFilePath) {
        Log.d(TAG, "Navigating to SendActivity with file: " + audioFilePath);
        RecordingData recordingData = new RecordingData(audioFilePath, new ArrayList<>(noteCards));
        Intent intent = new Intent(this, SendActivity.class);
        intent.putExtra("recordingData", recordingData);
        startActivity(intent);
        finish(); // Close this activity after starting the next one
    }

    // --- Note Dialogs (Add/Edit) ---
    // (Keep the showAddNoteDialog and showEditNoteDialog implementations from the previous response)
    // Ensure they check `isBound` and `recordingService` before accessing `recordingService.getElapsedTimeMillis()` etc.
    // Use `recordingService.getElapsedTimeMillis()` instead of activity-local timers for timestamps.

    private void showAddNoteDialog() {
        // Check if session is active (running or paused)
        if (!isBound || recordingService == null || !recordingService.isRecording()) {
            Toast.makeText(this, "Cannot add note - no active session.", Toast.LENGTH_SHORT).show();
            return;
        }

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        CheckBox cbTimestamp = dialogView.findViewById(R.id.cbTimestamp);
        // Default timestamp checked only if *actively* recording (not paused)
        cbTimestamp.setChecked(!recordingService.isPaused());

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_title_add_note)
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                        String title;
                        String timestampStr = "";
                        if (cbTimestamp.isChecked()) {
                            // Get current elapsed time from service
                            long currentElapsedMillis = recordingService.getElapsedTimeMillis();
                            timestampStr = formatElapsedTime(currentElapsedMillis);
                            title = getString(R.string.note_title_timestamped, timestampStr);
                        } else {
                            title = getString(R.string.note_title_generic, noteCards.size() + 1);
                        }
                        noteCards.add(new NoteCard(title, timestampStr, noteText, noteCards.size()));
                        noteCardAdapter.notifyItemInserted(noteCards.size() - 1);
                        rvNotes.scrollToPosition(noteCards.size() - 1);
                    }
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    private void showEditNoteDialog(NoteCard noteCardToEdit) {
        int currentAdapterPosition = -1;
        for (int i = 0; i < noteCards.size(); i++) {
            if (noteCards.get(i).getIndex() == noteCardToEdit.getIndex()) {
                currentAdapterPosition = i;
                break;
            }
        }
        if (currentAdapterPosition == -1) { return; /* Error handled previously */ }
        final int adapterPos = currentAdapterPosition;

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);
        etNote.setText(noteCardToEdit.getContent());

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_title_edit_note) + " (" + noteCardToEdit.getTitle() + ")")
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
                    String updatedNoteText = etNote.getText().toString().trim();
                    if (!updatedNoteText.isEmpty() && !updatedNoteText.equals(noteCardToEdit.getContent())) {
                        noteCardToEdit.setContent(updatedNoteText);
                        noteCards.set(adapterPos, noteCardToEdit);
                        noteCardAdapter.notifyItemChanged(adapterPos);
                    }
                })
                .setNeutralButton(R.string.button_delete, (dialogInterface, i) -> {
                    noteCards.remove(adapterPos);
                    for (int j = adapterPos; j < noteCards.size(); j++) {
                        noteCards.get(j).setIndex(noteCards.get(j).getIndex() - 1);
                    }
                    noteCardAdapter.notifyItemRemoved(adapterPos);
                    noteCardAdapter.notifyItemRangeChanged(adapterPos, noteCards.size() - adapterPos);
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }


    // --- Recording Indicator Logic ---
    // (Keep startRecordingIndicator, pauseRecordingIndicator, resumeRecordingIndicator, stopRecordingIndicator methods
    // exactly as they were in the previous response, they handle the visual state correctly)


    // Ensure startRecordingIndicator sets the text and color
    private void startRecordingIndicator() {
        recordingIndicator.setVisibility(View.VISIBLE);
        recordingStatusText.setText(R.string.status_recording); // Make sure this line is here
        recordingStatusText.setTextColor(Color.RED);             // And this one

        if (blinkRunnable == null) {
            blinkRunnable = new Runnable() {
                private boolean isVisible = true;
                @Override
                public void run() {
                    // Check if still recording and not paused before blinking
                    if (isBound && recordingService != null && recordingService.isRecording() && !recordingService.isPaused()) {
                        isVisible = !isVisible;
                        recordingIndicator.setAlpha(isVisible ? 1.0f : 0.3f);
                        blinkHandler.postDelayed(this, 500);
                    } else {
                        // Stop blinking if state changed
                        blinkHandler.removeCallbacks(this);
                        recordingIndicator.setAlpha(1.0f); // Ensure it's fully visible if stopped/paused
                    }
                }
            };
        }
        blinkHandler.removeCallbacks(blinkRunnable); // Remove previous runs
        recordingIndicator.setAlpha(1.0f); // Start fully visible
        blinkHandler.post(blinkRunnable); // Start blinking
    }

//    private void startRecordingIndicator() {
//        recordingIndicator.setVisibility(View.VISIBLE);
//        recordingStatusText.setText(R.string.status_recording);
//        recordingStatusText.setTextColor(Color.RED);
//
//        if (blinkRunnable == null) {
//            blinkRunnable = new Runnable() {
//                private boolean isVisible = true;
//                @Override
//                public void run() {
//                    isVisible = !isVisible;
//                    recordingIndicator.setAlpha(isVisible ? 1.0f : 0.3f);
//                    blinkHandler.postDelayed(this, 500);
//                }
//            };
//        }
//        blinkHandler.removeCallbacks(blinkRunnable);
//        blinkHandler.post(blinkRunnable);
//    }

    private void pauseRecordingIndicator() {
        blinkHandler.removeCallbacks(blinkRunnable);
        recordingIndicator.setAlpha(1.0f);
        recordingIndicator.setVisibility(View.VISIBLE);
        recordingStatusText.setText(R.string.status_paused);
        recordingStatusText.setTextColor(Color.parseColor("#FFA000")); // Orange
    }

    private void resumeRecordingIndicator() {
        startRecordingIndicator(); // Restart blinking, text/color handled here
    }

    private void stopRecordingIndicator() {
        blinkHandler.removeCallbacks(blinkRunnable);
        recordingIndicator.setVisibility(View.INVISIBLE);
        // Status text is set in updateUiBasedOnServiceState
    }


    // --- Utility Methods ---
    private String formatElapsedTime(long elapsedMillis) {
        long seconds = (elapsedMillis / 1000) % 60;
        long minutes = (elapsedMillis / (1000 * 60)) % 60;
        // Add hours if necessary: long hours = ...
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
    }
}