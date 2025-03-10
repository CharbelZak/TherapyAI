package com.example.therapyai.ui.sessions.defaultAudio;

import android.app.Service;
import android.content.Intent;
import android.media.MediaRecorder;
import android.os.Binder;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;

import java.io.File;
import java.io.IOException;

public class RecordingService extends Service {

    private static final String TAG = "RecordingService";

    private final IBinder binder = new LocalBinder();

    private MediaRecorder mediaRecorder;
    private File rawRecordingFile;  // unencrypted, ephemeral
    private boolean isRecording = false;
    private boolean isPaused = false;

    private Handler amplitudeHandler = new Handler();
    private Runnable amplitudeRunnable;

    public interface AmplitudeListener {
        void onAmplitudeChanged(int amplitude);
    }

    private AmplitudeListener amplitudeListener;

    public class LocalBinder extends Binder {
        public RecordingService getService() {
            return RecordingService.this;
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopRecordingInternal();
    }

    public void startRecording() {
        if (isRecording) return;

        // Create ephemeral file in internal cache (only your app can access it).
        rawRecordingFile = new File(getCacheDir(), "temp_recording_" + System.currentTimeMillis() + ".m4a");
        if (rawRecordingFile.exists()) {
            rawRecordingFile.delete();
        }

        mediaRecorder = new MediaRecorder();
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mediaRecorder.setAudioEncodingBitRate(128000);
        mediaRecorder.setAudioSamplingRate(44100);
        mediaRecorder.setOutputFile(rawRecordingFile.getAbsolutePath());

        try {
            mediaRecorder.prepare();
            mediaRecorder.start();
            isRecording = true;
            isPaused = false;
            startAmplitudeUpdates();
            Log.d(TAG, "Recording started");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void pauseRecording() {
        if (!isRecording || isPaused) return;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            mediaRecorder.pause();
            isPaused = true;
        }
    }

    public void resumeRecording() {
        if (!isRecording || !isPaused) return;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            mediaRecorder.resume();
            isPaused = false;
        }
    }

    public void stopRecording() {
        if (isRecording) {
            stopRecordingInternal();
        }
    }

    private void stopRecordingInternal() {
        stopAmplitudeUpdates();
        if (mediaRecorder != null) {
            try {
                mediaRecorder.stop();
            } catch (RuntimeException e) {
                e.printStackTrace();
            }
            mediaRecorder.reset();
            mediaRecorder.release();
            mediaRecorder = null;
        }
        isRecording = false;
        isPaused = false;
    }

    private void startAmplitudeUpdates() {
        amplitudeRunnable = new Runnable() {
            @Override
            public void run() {
                if (mediaRecorder != null && isRecording && !isPaused) {
                    try {
                        int amplitude = mediaRecorder.getMaxAmplitude();
                        if (amplitudeListener != null) {
                            amplitudeListener.onAmplitudeChanged(amplitude);
                        }
                    } catch (IllegalStateException e) {
                        // Handle case where mediaRecorder is in invalid state
                        Log.e(TAG, "Error getting amplitude", e);
                    }
                }
                amplitudeHandler.postDelayed(this, 50); // Update more frequently (50ms) for smoother visualization
            }
        };
        amplitudeHandler.post(amplitudeRunnable);
    }

    private void stopAmplitudeUpdates() {
        if (amplitudeRunnable != null) {
            amplitudeHandler.removeCallbacks(amplitudeRunnable);
            amplitudeRunnable = null;
        }
    }

    public File getRawRecordingFile() {
        return rawRecordingFile;
    }

    public boolean isRecording() {
        return isRecording;
    }

    public boolean isPaused() {
        return isPaused;
    }

    public void setAmplitudeListener(AmplitudeListener listener) {
        this.amplitudeListener = listener;
    }
}
