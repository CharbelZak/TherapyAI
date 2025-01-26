package com.example.therapyai.ui.sessions.defaultAudio;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.therapyai.ui.MainActivity;
import com.example.therapyai.R;

import java.io.File;
import java.io.IOException;



public class AudioRecordActivity extends AppCompatActivity {
    private static final String TAG = "AudioRecordActivity";
    private static final int REQUEST_RECORD_AUDIO_PERMISSION = 101;

    private AudioVisualizerView waveView;
    private Button btnStart, btnPauseResume, btnStop;

    private RecordingService recordingService;
    private boolean isBound = false;


    private TextView tvRecordingStatus;
    private Button btnStartRecording, btnPauseResumeRecording, btnStopRecording;

    private MediaRecorder mediaRecorder;
    private String audioFilePath;

    private boolean isRecording = false;
    private boolean isPaused = false;

    private boolean permissionToRecordAccepted = false;
    // WakeLock to keep CPU on (and allow screen dimming)
    private PowerManager.WakeLock wakeLock;


    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            RecordingService.LocalBinder binder = (RecordingService.LocalBinder) iBinder;
            recordingService = binder.getService();
            isBound = true;

            // Listen for amplitude changes
            recordingService.setAmplitudeListener(amplitude -> {
                // Update the wave view
                runOnUiThread(() -> {
                    waveView.updateAmplitude(amplitude);
                });
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            isBound = false;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio_record);

        tvRecordingStatus = findViewById(R.id.tvRecordingStatus);
        btnStartRecording = findViewById(R.id.btnStartRecording);
        btnPauseResumeRecording = findViewById(R.id.btnPauseResumeRecording);
        btnStopRecording = findViewById(R.id.btnStopRecording);

        // Request permissions
        checkAudioPermission();

        // Create or locate the audio file path
        // For large recordings, you might store in:
        // getExternalFilesDir(Environment.DIRECTORY_MUSIC)
        // or internal app storage (depends on your needs).
        // Example (temporary):
        audioFilePath = getExternalCacheDir().getAbsolutePath() + "/recorded_audio.3gp";

        // Initialize the UI for no active recording
        updateUIForState();

        btnStartRecording.setOnClickListener(v -> startRecording());
        btnPauseResumeRecording.setOnClickListener(v -> togglePauseResume());
        btnStopRecording.setOnClickListener(v -> stopRecordingAndAskForNotes());

        // Acquire a partial WakeLock so CPU remains on even if screen dims
        acquirePartialWakeLock();
    }

    private void acquirePartialWakeLock() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "MyApp::AudioRecordWakelock"
        );
        wakeLock.acquire();  // Keep CPU on
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
            wakeLock = null;
        }
    }

    // Handling the permission result
    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO_PERMISSION) {
            permissionToRecordAccepted = (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED);
        }
        if (!permissionToRecordAccepted) {
            Toast.makeText(this, "Recording permission denied", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    /**
     * 1) Prepares MediaRecorder
     * 2) Starts recording
     */
    private void startRecording() {
        if (!permissionToRecordAccepted) {
            Toast.makeText(this, "No permission to record!", Toast.LENGTH_SHORT).show();
            return;
        }
        if (isRecording) {
            // Already recording
            return;
        }

        try {
            mediaRecorder = new MediaRecorder();
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP);
            mediaRecorder.setOutputFile(audioFilePath);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);

            mediaRecorder.prepare();
            mediaRecorder.start();
            isRecording = true;
            isPaused = false;

            updateUIForState();
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to start recording.", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Toggles between pause() and resume() if we are on API 24+ (which we are).
     */
    private void togglePauseResume() {
        if (!isRecording) {
            return; // Not recording yet
        }
        if (!isPaused) {
            // Pause
            pauseRecording();
        } else {
            // Resume
            resumeRecording();
        }
    }

    private void pauseRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            mediaRecorder.pause();
            isPaused = true;
            updateUIForState();
        }
    }

    private void resumeRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            mediaRecorder.resume();
            isPaused = false;
            updateUIForState();
        }
    }

    private void stopRecordingAndAskForNotes() {
        // Stop properly, then ask user for notes
        stopRecording(true);
    }

    /**
     * Stop the recorder if it's active.
     * If askForNotes == true, we show the notes dialog before uploading.
     * If askForNotes == false (e.g., onPause or app kill), we directly upload with no notes prompt.
     */
    private void stopRecording(boolean askForNotes) {
        if (mediaRecorder != null && isRecording) {
            try {
                mediaRecorder.stop();
                mediaRecorder.release();
            } catch (RuntimeException e) {
                // If the user taps STOP in an odd state or pause() used incorrectly,
                // the mediaRecorder might throw. Handle gracefully.
                e.printStackTrace();
            }
            mediaRecorder = null;

            isRecording = false;
            isPaused = false;
            updateUIForState();

            if (askForNotes) {
                askUserForNotes();
            } else {
                // Direct upload
                uploadDataToCloud(null);
            }
        }
    }

    /**
     * Show a dialog for user to input notes about the recording.
     */
    private void askUserForNotes() {
        final EditText input = new EditText(this);
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Recording Stopped");
        builder.setMessage("Enter any notes about this recording:");
        builder.setView(input);

        builder.setPositiveButton("Upload", (dialog, which) -> {
            String notes = input.getText().toString();
            uploadDataToCloud(notes);
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> {
            // If user cancels, decide what to do:
            // We'll upload anyway with empty notes.
            uploadDataToCloud("");
        });
        builder.show();
    }

    /**
     * Upload the audio plus any associated form data to the cloud.
     * TODO: template taken from gpt, change later and use functions from data.remote
     */
    private void uploadDataToCloud(String notes) {
        // The audio file is located at audioFilePath.
        // In real code, do your long upload in a background thread.
        // For large files, consider chunked or streaming uploads.
        // E.g., using Retrofit, OkHttp, or WorkManager.

        Toast.makeText(this, "Uploading data. Please wait...", Toast.LENGTH_SHORT).show();

        // Pseudo-code:
        // File audioFile = new File(audioFilePath);
        // if (audioFile.exists()) { ... upload it ... }

        // If successful:
        Toast.makeText(this, "Data uploaded!", Toast.LENGTH_SHORT).show();


        // Go back to the main activity
        Intent intent = new Intent(AudioRecordActivity.this, MainActivity.class);
        startActivity(intent);
        finish();
    }

    /**
     * Update the text and button states based on whether we are recording or paused.
     */
    private void updateUIForState() {
        if (!isRecording) {
            tvRecordingStatus.setText("Status: Not Recording");
            btnStartRecording.setVisibility(View.VISIBLE);
            btnPauseResumeRecording.setVisibility(View.GONE);
            btnStopRecording.setVisibility(View.GONE);
        } else {
            if (isPaused) {
                tvRecordingStatus.setText("Status: Paused");
                btnPauseResumeRecording.setText("Resume");
            } else {
                tvRecordingStatus.setText("Status: Recording...");
                btnPauseResumeRecording.setText("Pause");
            }
            btnStartRecording.setVisibility(View.GONE);
            btnPauseResumeRecording.setVisibility(View.VISIBLE);
            btnStopRecording.setVisibility(View.VISIBLE);
        }
    }

    /**
     * If the user presses Home or the app otherwise goes to background,
     * we consider that a pause event. We will stop recording automatically
     * (without asking for notes).
     *
     * Alternatively, you can choose to keep recording in the background,
     * but that requires foreground services, notifications, etc.
     */
    @Override
    protected void onPause() {
        super.onPause();
        if (isRecording) {
            stopRecording(false);  // stop & auto-upload, no note prompt
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        releaseWakeLock();
        if (isRecording) {
            stopRecording(false);  // stop & auto-upload, no note prompt
        }
    }

    // Request RECORD_AUDIO permission
    private void checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    REQUEST_RECORD_AUDIO_PERMISSION);
        }
    }


    /**
     * Placeholder method to upload the file to Google Drive.
     */
    private void uploadToGoogleDrive(File file) {
        // In a real implementation, you need either:
        // 1) The Google Drive REST API and the relevant OAuth2 flow, or
        // 2) The Android Google Drive API (deprecated but still in use for some).
        // For brevity, we show a dummy method call:
        new Thread(() -> {
            try {
                // Simulate network upload
                Thread.sleep(3000);
                Log.d(TAG, "File " + file.getName() + " uploaded to Google Drive successfully.");
                // Optionally delete the local file after upload:
                file.delete();

                runOnUiThread(() -> {
                    Toast.makeText(AudioRecordActivity.this,
                            "Upload finished (dummy). Local file deleted.",
                            Toast.LENGTH_LONG).show();
                });
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }).start();
    }
}
