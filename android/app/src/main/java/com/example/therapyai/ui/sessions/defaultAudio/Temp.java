package com.example.therapyai.ui.sessions.defaultAudio;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.therapyai.R;

import java.io.File;


import androidx.annotation.NonNull;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;
import android.widget.Toast;

import com.example.therapyai.utils.AESUtil;
import com.example.therapyai.utils.HIPAAKeyManager;

import javax.crypto.SecretKey;

public class Temp extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int REQUEST_RECORD_AUDIO_PERMISSION = 101;

    private AudioVisualizerView waveView;
    private Button btnStart, btnPauseResume, btnStop;

    private RecordingService recordingService;
    private boolean isBound = false;

    // We'll hold a session key for encryption in memory
    private SecretKey sessionKey;

    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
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
        setContentView(R.layout.activity_temp);
        waveView = findViewById(R.id.waveView);
        btnStart = findViewById(R.id.btnStart);
        btnPauseResume = findViewById(R.id.btnPauseResume);
        btnStop = findViewById(R.id.btnStop);

        checkAudioPermission();

        // Generate an AES key for this session (demo purposes)
        try {
            sessionKey = HIPAAKeyManager.getOrCreateKey();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to generate encryption key", Toast.LENGTH_LONG).show();
            finish();
        }

        // Bind/Start the service
        Intent intent = new Intent(this, RecordingService.class);
        startService(intent); // keep service alive
        bindService(intent, serviceConnection, BIND_AUTO_CREATE);

        btnStart.setOnClickListener(v -> {
            if (isBound) {
                recordingService.startRecording();
                btnStart.setEnabled(false);
                btnPauseResume.setEnabled(true);
                btnStop.setEnabled(true);
            }
        });

        btnPauseResume.setOnClickListener(v -> {
            if (!isBound) return;
            if (!recordingService.isPaused()) {
                recordingService.pauseRecording();
                btnPauseResume.setText("Resume");
            } else {
                recordingService.resumeRecording();
                btnPauseResume.setText("Pause");
            }
        });

        btnStop.setOnClickListener(v -> {
            if (!isBound || !recordingService.isRecording()) return;
            recordingService.stopRecording();
            btnStart.setEnabled(true);
            btnPauseResume.setEnabled(false);
            btnPauseResume.setText("Pause");
            btnStop.setEnabled(false);

            // We have an unencrypted file
            File rawFile = recordingService.getRawRecordingFile();
            if (rawFile != null && rawFile.exists()) {
                Toast.makeText(this, "Encrypting & uploading...", Toast.LENGTH_SHORT).show();
                new Thread(() -> handleEncryptionAndUpload(rawFile)).start();
            }
        });
    }

    private void handleEncryptionAndUpload(File rawFile) {
        try {
            // 1) Create a new file for encryption
            File encryptedFile = new File(getCacheDir(), rawFile.getName() + ".enc");

            // 2) Encrypt
            AESUtil.encryptFile(rawFile, encryptedFile, sessionKey);

            // 3) Secure-delete the raw file
            AESUtil.secureDelete(rawFile);

            // 4) Upload the encrypted file
            // In a real scenario, you'd have an access token or use the Google API client.
            // Below is a placeholder. Example for REST might be:
            //   uploadFileToDrive(encryptedFile, myAccessToken);
            // We'll just simulate that upload with a dummy sleep:
            Thread.sleep(2000); // pretend uploading
            Log.d(TAG, "Encrypted file uploaded to Google Drive (dummy).");

            // 5) Secure-delete the encrypted file
            AESUtil.secureDelete(encryptedFile);

            runOnUiThread(() -> Toast.makeText(Temp.this,
                    "Successfully uploaded. Local data removed.",
                    Toast.LENGTH_LONG).show());

        } catch (Exception e) {
            e.printStackTrace();
            runOnUiThread(() -> Toast.makeText(Temp.this,
                    "Upload failed: " + e.getMessage(),
                    Toast.LENGTH_LONG).show());
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // We do NOT unbind here; we want the service to continue if we want background recording.
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isBound) {
            unbindService(serviceConnection);
            isBound = false;
        }
        // If the app is fully destroyed (e.g. user swipes away), we stop the service,
        // which discards partial recordings (if not already stopped).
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

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO_PERMISSION) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted
            } else {
                Toast.makeText(this, "Recording permission required", Toast.LENGTH_LONG).show();
            }
        }
    }
}


//
//public class Temp extends AppCompatActivity {
//    private static final int PERMISSION_REQUEST_CODE = 1;
//    private MediaRecorder mediaRecorder;
//    private String audioFilePath;
//
//    private boolean isRecording = false;
//    private boolean isPaused = false;
//    private long startTime = 0;
//    private long timeInMilliseconds = 0;
//    private Handler handler = new Handler();
//    private Timer timer;
//    private Handler timerHandler = new Handler();
//    private Runnable timerRunnable; // keep a reference so we can stop it
//    private AudioVisualization audioVisualization;
//    private GLAudioVisualizationView glAudioVisualizationView;
//    private RecordingService mediaRecorderDbmHandler;
//
//    private ImageButton recordButton;
//    private Button playPauseButton;
//    private Button stopSubmitButton;
//    private EditText notesEditText;
//    private TextView timerTextView;
//
//    @Override
//    protected void onCreate(Bundle savedInstanceState) {
//        super.onCreate(savedInstanceState);
//        setContentView(R.layout.activity_temp);
//        audioVisualization = (AudioVisualization) glAudioVisualizationView;
//        // Initialize views
//        initializeViews();
//
//        // Check and request permissions
//        if (!hasPermissions()) {
//            requestPermissions();
//        }
//
//        // Set up click listeners
//        setupClickListeners();
//
//        // Handle back press
//        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
//            @Override
//            public void handleOnBackPressed() {
//                if (isRecording) {
//                    new AlertDialog.Builder(Temp.this)
//                            .setTitle("Cancel Recording")
//                            .setMessage("Are you sure you want to cancel? All recording data will be lost.")
//                            .setPositiveButton("Yes", (dialog, which) -> {
//                                cleanupAndFinish();
//                            })
//                            .setNegativeButton("No", null)
//                            .show();
//                } else {
//                    setEnabled(false);
//                    getOnBackPressedDispatcher().onBackPressed();
//                }
//            }
//        });
//    }
//
//    private void initializeViews() {
//        // Link your UI elements
//        recordButton = findViewById(R.id.recordButton);
//        playPauseButton = findViewById(R.id.playPauseButton);
//        stopSubmitButton = findViewById(R.id.stopSubmitButton);
//        notesEditText = findViewById(R.id.notesEditText);
//        timerTextView = findViewById(R.id.timerTextView);
//
//        // Find the Cleveroad visualizer
//        glAudioVisualizationView = findViewById(R.id.visualizer);
//        mediaRecorderDbmHandler = new RecordingService();
//        glAudioVisualizationView.linkTo(mediaRecorderDbmHandler);
//
//
//        // Initially hide some views
//        playPauseButton.setVisibility(View.GONE);
//        stopSubmitButton.setVisibility(View.GONE);
//        glAudioVisualizationView.setVisibility(View.GONE);
//    }
//
//    private boolean hasPermissions() {
//        int recordPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO);
//        return recordPermission == PackageManager.PERMISSION_GRANTED;
//    }
//
//    private void requestPermissions() {
//        ActivityCompat.requestPermissions(
//                this,
//                new String[]{Manifest.permission.RECORD_AUDIO},
//                PERMISSION_REQUEST_CODE
//        );
//    }
//
//    private void setupClickListeners() {
//        recordButton.setOnClickListener(v -> {
//            if (!isRecording) {
//                startRecording();
//            }
//        });
//
//        playPauseButton.setOnClickListener(v -> {
//            if (isRecording) {
//                if (isPaused) {
//                    resumeRecording();
//                } else {
//                    pauseRecording();
//                }
//            }
//        });
//
//        stopSubmitButton.setOnClickListener(v -> {
//            showStopConfirmationDialog();
//        });
//    }
//
//    private void startRecording() {
//        audioFilePath = getExternalCacheDir().getAbsolutePath() + "/recording.mp3";
//        mediaRecorder = new MediaRecorder();
//        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
//        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
//        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
//        mediaRecorder.setOutputFile(audioFilePath);
//
//        try {
//            mediaRecorder.prepare();
//            mediaRecorder.start();
//            isRecording = true;
//            startTime = System.currentTimeMillis();
//            startTimer();
//
//            // Update UI
//            recordButton.setVisibility(View.GONE);
//            playPauseButton.setVisibility(View.VISIBLE);
//            stopSubmitButton.setVisibility(View.VISIBLE);
//            glAudioVisualizationView.setVisibility(View.VISIBLE);
//
//            // Start amplitude updates with MediaRecorder
//            startAmplitudeUpdates();
//
//        } catch (IOException e) {
//            e.printStackTrace();
//        }
//    }
//
//    private void pauseRecording() {
//
//        mediaRecorder.pause();
//        isPaused = true;
//        playPauseButton.setText("Resume");
//        stopTimer();
//
//    }
//
//    private void resumeRecording() {
//
//        mediaRecorder.resume();
//        isPaused = false;
//        playPauseButton.setText("Pause");
//        startTimer();
//
//    }
//
//    private void stopRecording() {
//        if (isRecording) {
//            mediaRecorder.stop();
//            mediaRecorder.release();
//            mediaRecorder = null;
//            isRecording = false;
//            stopTimer();
//
//            // Launch summary activity
//            launchSummaryActivity();
//        }
//    }
//
//    private void startTimer() {
//        startTime = System.currentTimeMillis();
//        timerRunnable = new Runnable() {
//            @Override
//            public void run() {
//                timeInMilliseconds = System.currentTimeMillis() - startTime;
//                updateTimer();
//                // Re-post this Runnable 1000 ms later
//                timerHandler.postDelayed(this, 1000);
//            }
//        };
//        // Start immediately
//        timerHandler.post(timerRunnable);
//    }
//
//    private void stopTimer() {
//        if (timerRunnable != null) {
//            timerHandler.removeCallbacks(timerRunnable);
//            timerRunnable = null;
//        }
//    }
//
//
//    private void updateTimer() {
//        runOnUiThread(() -> {
//            long seconds = timeInMilliseconds / 1000;
//            long minutes = seconds / 60;
//            seconds = seconds % 60;
//            timerTextView.setText(String.format("%02d:%02d", minutes, seconds));
//        });
//    }
//
//    /**
//     * Continuously read the max amplitude from MediaRecorder and feed it to the visualizer.
//     */
//    private void startAmplitudeUpdates() {
//        Handler amplitudeHandler = new Handler();
//        amplitudeHandler.post(new Runnable() {
//            @Override
//            public void run() {
//                if (isRecording && !isPaused && mediaRecorder != null) {
//                    int amplitude = mediaRecorder.getMaxAmplitude();
//                    // Feed amplitude into our custom DbmHandler
//                    mediaRecorderDbmHandler.setCurrentAmplitude(amplitude);
//                    amplitudeHandler.postDelayed(this, 100);
//                }
//            }
//        });
//    }
//
//    private void showStopConfirmationDialog() {
//        new AlertDialog.Builder(this)
//                .setTitle("Stop Recording")
//                .setMessage("Are you sure you want to stop recording and proceed to summary?")
//                .setPositiveButton("Yes", (dialog, which) -> {
//                    stopRecording();
//                })
//                .setNegativeButton("No", null)
//                .show();
//    }
//
//    private void launchSummaryActivity() {
//        Intent intent = new Intent(this, SummaryActivity.class);
//        intent.putExtra("audioFilePath", audioFilePath);
//        intent.putExtra("notes", notesEditText.getText().toString());
//        startActivity(intent);
//        finish();
//    }
//
//    private void cleanupAndFinish() {
//        if (mediaRecorder != null) {
//            mediaRecorder.release();
//            mediaRecorder = null;
//        }
//        // Delete the recording file if it exists
//        File file = new File(audioFilePath);
//        if (file.exists()) {
//            file.delete();
//        }
//        finish();
//    }
//
//    @Override
//    protected void onDestroy() {
//        super.onDestroy();
//        if (mediaRecorder != null) {
//            mediaRecorder.release();
//            mediaRecorder = null;
//        }
//    }
//
//    // Make sure the visualizer also gets resumed/paused with the activity
//    @Override
//    protected void onResume() {
//        super.onResume();
//        if (glAudioVisualizationView != null) {
//            glAudioVisualizationView.onResume();
//        }
//    }
//
//    @Override
//    protected void onPause() {
//        if (glAudioVisualizationView != null) {
//            glAudioVisualizationView.onPause();
//        }
//        super.onPause();
//    }
//}
