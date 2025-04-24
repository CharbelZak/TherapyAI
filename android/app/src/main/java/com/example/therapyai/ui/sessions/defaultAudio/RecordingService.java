package com.example.therapyai.ui.sessions.defaultAudio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.MediaRecorder;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import androidx.core.app.NotificationCompat;

import com.example.therapyai.R;
import com.example.therapyai.ui.sessions.session.SessionHostActivity;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RecordingService extends Service {

    private static final String TAG = "RecordingService";
    private static final String CHANNEL_ID = "RecordingServiceChannel";
    private static final int NOTIFICATION_ID = 1;

    private final IBinder binder = new LocalBinder();
    private MediaRecorder mediaRecorder;
    private File rawRecordingFile;
    private volatile boolean isRecording = false;
    private volatile boolean isPaused = false;

    private Handler amplitudeHandler;
    private Runnable amplitudeRunnable;
    private AmplitudeListener amplitudeListener;

    private long startTimeMillis = 0;
    private long timeWhenPausedMillis = 0;

    private ExecutorService executorService = Executors.newSingleThreadExecutor();

    public interface AmplitudeListener {
        void onAmplitudeChanged(int amplitude);
    }

    public class LocalBinder extends Binder {
        RecordingService getService() {
            return RecordingService.this;
        }
    }

    // --- Lifecycle Methods ---

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");

        amplitudeHandler = new Handler(Looper.getMainLooper());
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "onStartCommand received");

        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        Log.d(TAG, "onBind");
        return binder;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.d(TAG, "onUnbind");
        // Allow re-binding
        return true;
    }

    @Override
    public void onRebind(Intent intent) {
        super.onRebind(intent);
        Log.d(TAG, "onRebind");
    }


    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.w(TAG, "onDestroy - Service is being destroyed!");

        stopRecordingInternal(true);

        executorService.shutdown();

        if (rawRecordingFile != null && rawRecordingFile.exists()) {

            Log.w(TAG, "Service onDestroy: Raw recording file might be orphaned (Activity should have handled it): " + rawRecordingFile.getAbsolutePath());
        }
        rawRecordingFile = null;
        amplitudeListener = null;
        Log.d(TAG,"RecordingService onDestroy finished.");
    }


    public void startRecording() throws IOException {
        if (isRecording) {
            Log.w(TAG, "startRecording called but already recording.");
            return;
        }

        Log.d(TAG, "Attempting to start recording...");
        rawRecordingFile = new File(getCacheDir(), "temp_rec_" + System.currentTimeMillis() + ".m4a");
        if (rawRecordingFile.exists() && !rawRecordingFile.delete()) {
            Log.w(TAG,"Could not delete existing temp file.");
        }

        mediaRecorder = new MediaRecorder();
        try {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioEncodingBitRate(128000);
            mediaRecorder.setAudioSamplingRate(44100);
            mediaRecorder.setOutputFile(rawRecordingFile.getAbsolutePath());
            mediaRecorder.prepare();
            mediaRecorder.start();

            isRecording = true;
            isPaused = false;
            Log.i(TAG, "Recording started successfully. File: " + rawRecordingFile.getAbsolutePath());

            startForeground(NOTIFICATION_ID, createNotification("Recording session..."));
            startTimeMillis = SystemClock.elapsedRealtime();
            timeWhenPausedMillis = 0;
            startAmplitudeUpdates();

        } catch (IOException | IllegalStateException e) {
            Log.e(TAG, "MediaRecorder start/prepare failed", e);
            stopRecordingInternal(false);
            throw new IOException("MediaRecorder setup failed", e);
        }
    }

    public void pauseRecording() {
        if (!isRecording || isPaused || mediaRecorder == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder.pause();
                isPaused = true;
                timeWhenPausedMillis = SystemClock.elapsedRealtime() - startTimeMillis;
                updateNotification("Recording paused");
                Log.i(TAG, "Recording paused.");
                stopAmplitudeUpdates();
            } catch (IllegalStateException e) {
                Log.e(TAG, "Failed to pause MediaRecorder", e);
            }
        }
    }

    public void resumeRecording() {
        if (!isRecording || !isPaused || mediaRecorder == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder.resume();
                isPaused = false;
                startTimeMillis = SystemClock.elapsedRealtime() - timeWhenPausedMillis; // Adjust start time
                updateNotification("Recording session...");
                Log.i(TAG, "Recording resumed.");
                startAmplitudeUpdates(); // Resume visualizer updates
            } catch (IllegalStateException e) {
                Log.e(TAG, "Failed to resume MediaRecorder", e);
            }
        }
    }

    /** Stops recording and removes the foreground notification. Called by Activity on finish/cancel. */
    public void stopRecordingAndForeground() {
        stopRecordingInternal(true);
    }

    private void stopRecordingInternal(boolean stopForeground) {
        Log.d(TAG, "stopRecordingInternal called. stopForeground=" + stopForeground);
        stopAmplitudeUpdates();

        if (mediaRecorder != null) {
            if (isRecording || isPaused) {
                try {
                    mediaRecorder.stop();
                    Log.d(TAG, "MediaRecorder stopped.");
                } catch (RuntimeException stopException) {
                    Log.e(TAG, "RuntimeException stopping MediaRecorder (might happen if already stopped): " + stopException.getMessage());
                }
            }
            try {
                mediaRecorder.reset();
                mediaRecorder.release();
                Log.d(TAG, "MediaRecorder released.");
            } catch (Exception e) {
                Log.e(TAG, "Exception during MediaRecorder reset/release: " + e.getMessage());
            }
            mediaRecorder = null;
        } else {
            Log.d(TAG, "stopRecordingInternal: MediaRecorder was already null.");
        }


        isRecording = false;
        isPaused = false;
        startTimeMillis = 0;
        timeWhenPausedMillis = 0;

        if (stopForeground) {
            Log.d(TAG, "Stopping foreground service state.");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true); // Remove notification for older versions
            }
        }
        Log.d(TAG, "stopRecordingInternal finished.");
    }

    public boolean isRecording() {
        return isRecording;
    }

    public boolean isPaused() {
        return isPaused;
    }

    public File getRawRecordingFile() {
        return rawRecordingFile;
    }

    public long getElapsedTimeMillis() {
        if (!isRecording) {
            return 0;
        }
        if (isPaused) {
            return timeWhenPausedMillis;
        } else {
            return SystemClock.elapsedRealtime() - startTimeMillis;
        }
    }

    // --- Amplitude Updates ---
    private void startAmplitudeUpdates() {
        if (amplitudeRunnable != null) return;
        amplitudeRunnable = new Runnable() {
            @Override
            public void run() {
                if (mediaRecorder != null && isRecording && !isPaused) {
                    try {
                        int amplitude = mediaRecorder.getMaxAmplitude();
                        if (amplitudeListener != null) {
                            // Post to main thread for UI safety
                            amplitudeHandler.post(() -> {
                                if (amplitudeListener != null) { // Check again inside lambda
                                    amplitudeListener.onAmplitudeChanged(amplitude);
                                }
                            });
                        }
                        // Schedule next update if still valid
                        amplitudeHandler.postDelayed(this, 100); // Update interval
                    } catch (IllegalStateException e) {
                        Log.e(TAG, "Amplitude Error: Recorder state changed?", e);
                        stopAmplitudeUpdates();
                    }
                } else {
                    stopAmplitudeUpdates(); // Stop if state changed
                }
            }
        };
        amplitudeHandler.post(amplitudeRunnable); // Start the first update
    }

    private void stopAmplitudeUpdates() {
        if (amplitudeRunnable != null) {
            amplitudeHandler.removeCallbacks(amplitudeRunnable);
            amplitudeRunnable = null;
        }
    }

    public void setAmplitudeListener(AmplitudeListener listener) {
        this.amplitudeListener = listener;
    }

    // --- Foreground Service Notification ---
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Audio Recording",
                    NotificationManager.IMPORTANCE_LOW); // Low importance = no sound/vibration
            channel.setDescription("Displays status while recording audio session");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification createNotification(String text) {
        Intent notificationIntent = new Intent(this, SessionHostActivity.class);
        notificationIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        int smallIconRes = R.drawable.baseline_mic_24; // Example icon

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("TherapyAI Session")
                .setContentText(text)
                .setSmallIcon(smallIconRes)
                .setContentIntent(pendingIntent) // Opens activity on tap
                .setOngoing(true) // Makes it non-dismissible by user swipe
                .setOnlyAlertOnce(true) // Don't alert repeatedly for updates
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC) // Content shown on lock screen
                .build();
    }

    private void updateNotification(String text) {
        Notification notification = createNotification(text);
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, notification);
        }
    }
}