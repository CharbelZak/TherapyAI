package com.example.therapyai.ui.sessions.defaultAudio;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.cleveroad.audiovisualization.AudioVisualization;
import com.cleveroad.audiovisualization.GLAudioVisualizationView;
import com.example.therapyai.R;

import java.io.File;
import java.io.IOException;
import java.util.Timer;
import java.util.TimerTask;

public class Temp extends AppCompatActivity {
    private static final int PERMISSION_REQUEST_CODE = 1;
    private MediaRecorder mediaRecorder;
    private String audioFilePath;

    private boolean isRecording = false;
    private boolean isPaused = false;
    private long startTime = 0;
    private long timeInMilliseconds = 0;
    private Handler handler = new Handler();
    private Timer timer;
    private Handler timerHandler = new Handler();
    private Runnable timerRunnable; // keep a reference so we can stop it
    private AudioVisualization audioVisualization;
    private GLAudioVisualizationView glAudioVisualizationView;
    private MediaRecorderDbmHandler mediaRecorderDbmHandler;

    private ImageButton recordButton;
    private Button playPauseButton;
    private Button stopSubmitButton;
    private EditText notesEditText;
    private TextView timerTextView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_temp);
        audioVisualization = (AudioVisualization) glAudioVisualizationView;
        // Initialize views
        initializeViews();

        // Check and request permissions
        if (!hasPermissions()) {
            requestPermissions();
        }

        // Set up click listeners
        setupClickListeners();

        // Handle back press
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isRecording) {
                    new AlertDialog.Builder(Temp.this)
                            .setTitle("Cancel Recording")
                            .setMessage("Are you sure you want to cancel? All recording data will be lost.")
                            .setPositiveButton("Yes", (dialog, which) -> {
                                cleanupAndFinish();
                            })
                            .setNegativeButton("No", null)
                            .show();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void initializeViews() {
        // Link your UI elements
        recordButton = findViewById(R.id.recordButton);
        playPauseButton = findViewById(R.id.playPauseButton);
        stopSubmitButton = findViewById(R.id.stopSubmitButton);
        notesEditText = findViewById(R.id.notesEditText);
        timerTextView = findViewById(R.id.timerTextView);

        // Find the Cleveroad visualizer
        glAudioVisualizationView = findViewById(R.id.visualizer);
        mediaRecorderDbmHandler = new MediaRecorderDbmHandler();
        glAudioVisualizationView.linkTo(mediaRecorderDbmHandler);


        // Initially hide some views
        playPauseButton.setVisibility(View.GONE);
        stopSubmitButton.setVisibility(View.GONE);
        glAudioVisualizationView.setVisibility(View.GONE);
    }

    private boolean hasPermissions() {
        int recordPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO);
        return recordPermission == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermissions() {
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.RECORD_AUDIO},
                PERMISSION_REQUEST_CODE
        );
    }

    private void setupClickListeners() {
        recordButton.setOnClickListener(v -> {
            if (!isRecording) {
                startRecording();
            }
        });

        playPauseButton.setOnClickListener(v -> {
            if (isRecording) {
                if (isPaused) {
                    resumeRecording();
                } else {
                    pauseRecording();
                }
            }
        });

        stopSubmitButton.setOnClickListener(v -> {
            showStopConfirmationDialog();
        });
    }

    private void startRecording() {
        audioFilePath = getExternalCacheDir().getAbsolutePath() + "/recording.mp3";
        mediaRecorder = new MediaRecorder();
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mediaRecorder.setOutputFile(audioFilePath);

        try {
            mediaRecorder.prepare();
            mediaRecorder.start();
            isRecording = true;
            startTime = System.currentTimeMillis();
            startTimer();

            // Update UI
            recordButton.setVisibility(View.GONE);
            playPauseButton.setVisibility(View.VISIBLE);
            stopSubmitButton.setVisibility(View.VISIBLE);
            glAudioVisualizationView.setVisibility(View.VISIBLE);

            // Start amplitude updates with MediaRecorder
            startAmplitudeUpdates();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void pauseRecording() {

        mediaRecorder.pause();
        isPaused = true;
        playPauseButton.setText("Resume");
        stopTimer();

    }

    private void resumeRecording() {

        mediaRecorder.resume();
        isPaused = false;
        playPauseButton.setText("Pause");
        startTimer();

    }

    private void stopRecording() {
        if (isRecording) {
            mediaRecorder.stop();
            mediaRecorder.release();
            mediaRecorder = null;
            isRecording = false;
            stopTimer();

            // Launch summary activity
            launchSummaryActivity();
        }
    }

    private void startTimer() {
        startTime = System.currentTimeMillis();
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                timeInMilliseconds = System.currentTimeMillis() - startTime;
                updateTimer();
                // Re-post this Runnable 1000 ms later
                timerHandler.postDelayed(this, 1000);
            }
        };
        // Start immediately
        timerHandler.post(timerRunnable);
    }

    private void stopTimer() {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
            timerRunnable = null;
        }
    }


    private void updateTimer() {
        runOnUiThread(() -> {
            long seconds = timeInMilliseconds / 1000;
            long minutes = seconds / 60;
            seconds = seconds % 60;
            timerTextView.setText(String.format("%02d:%02d", minutes, seconds));
        });
    }

    /**
     * Continuously read the max amplitude from MediaRecorder and feed it to the visualizer.
     */
    private void startAmplitudeUpdates() {
        Handler amplitudeHandler = new Handler();
        amplitudeHandler.post(new Runnable() {
            @Override
            public void run() {
                if (isRecording && !isPaused && mediaRecorder != null) {
                    int amplitude = mediaRecorder.getMaxAmplitude();
                    // Feed amplitude into our custom DbmHandler
                    mediaRecorderDbmHandler.setCurrentAmplitude(amplitude);
                    amplitudeHandler.postDelayed(this, 100);
                }
            }
        });
    }

    private void showStopConfirmationDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Stop Recording")
                .setMessage("Are you sure you want to stop recording and proceed to summary?")
                .setPositiveButton("Yes", (dialog, which) -> {
                    stopRecording();
                })
                .setNegativeButton("No", null)
                .show();
    }

    private void launchSummaryActivity() {
        Intent intent = new Intent(this, SummaryActivity.class);
        intent.putExtra("audioFilePath", audioFilePath);
        intent.putExtra("notes", notesEditText.getText().toString());
        startActivity(intent);
        finish();
    }

    private void cleanupAndFinish() {
        if (mediaRecorder != null) {
            mediaRecorder.release();
            mediaRecorder = null;
        }
        // Delete the recording file if it exists
        File file = new File(audioFilePath);
        if (file.exists()) {
            file.delete();
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mediaRecorder != null) {
            mediaRecorder.release();
            mediaRecorder = null;
        }
    }

    // Make sure the visualizer also gets resumed/paused with the activity
    @Override
    protected void onResume() {
        super.onResume();
        if (glAudioVisualizationView != null) {
            glAudioVisualizationView.onResume();
        }
    }

    @Override
    protected void onPause() {
        if (glAudioVisualizationView != null) {
            glAudioVisualizationView.onPause();
        }
        super.onPause();
    }
}
