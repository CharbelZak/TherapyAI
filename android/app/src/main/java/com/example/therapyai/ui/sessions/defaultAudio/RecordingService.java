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
import android.security.keystore.UserNotAuthenticatedException;
import android.util.Base64;
import android.util.Log;
import androidx.core.app.NotificationCompat;

import com.example.therapyai.R;
import com.example.therapyai.ui.sessions.session.SessionHostActivity;
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.HIPAAKeyManager;

import java.io.File;
import java.io.IOException;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class RecordingService extends Service {

    private static final String TAG = "RecordingService";
    private static final String CHANNEL_ID = "RecordingServiceChannel";
    private static final int NOTIFICATION_ID = 1;

    private final IBinder binder = new LocalBinder();
    private MediaRecorder mediaRecorder;
    private File encryptedRecordingFile; // NEW: File will be encrypted from the start
    private FileOutputStream fileOutputStream; // Underlying stream for CipherOutputStream
    private CipherOutputStream cipherOutputStream; // Stream for encryption

    private SecretKey currentSessionDEK = null; // To hold the plaintext DEK during recording
    private String currentEncryptedDEK_Base64 = null;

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
        stopRecordingInternal(true, false);
        executorService.shutdown();

        if (encryptedRecordingFile != null && encryptedRecordingFile.exists()) {
            Log.w(TAG, "Service onDestroy: Encrypted recording file might be orphaned: " + encryptedRecordingFile.getAbsolutePath());
        }
        encryptedRecordingFile = null;
        amplitudeListener = null;

        // Clear sensitive keys from memory
        if (currentSessionDEK != null) {
            currentSessionDEK = null;
        }
        currentEncryptedDEK_Base64 = null;
        Log.d(TAG,"RecordingService onDestroy finished.");
    }

    public void startRecording() throws IOException, SecurityException {
        if (isRecording) {
            Log.w(TAG, "startRecording called but already recording.");
            return;
        }

        Log.d(TAG, "Attempting to start recording (DEK-encrypted)...");
        encryptedRecordingFile = new File(getCacheDir(), "enc_rec_" + System.currentTimeMillis() + ".aes");
        if (encryptedRecordingFile.exists() && !encryptedRecordingFile.delete()) {
            Log.w(TAG,"Could not delete existing temp encrypted file: " + encryptedRecordingFile.getName());
        }

        try {
            currentSessionDEK = AESUtil.generateRandomAesKey();
            Log.d(TAG, "SERVICE_DEK_RAW_HASH: " + Arrays.hashCode(currentSessionDEK.getEncoded()));
            SecretKey kek = HIPAAKeyManager.getOrCreateKey(); // This can throw UserNotAuthenticatedException

            byte[] dekBytes = currentSessionDEK.getEncoded();
            byte[] encryptedDEKBytes = AESUtil.encryptAesGcm(dekBytes, kek);
            currentEncryptedDEK_Base64 = Base64.encodeToString(encryptedDEKBytes, Base64.NO_WRAP);
            Log.d(TAG, "SERVICE_ENCRYPTED_DEK_B64_PREFIX: " + (currentEncryptedDEK_Base64.length() > 16 ? currentEncryptedDEK_Base64.substring(0, 16) : currentEncryptedDEK_Base64));
            Arrays.fill(dekBytes, (byte) 0);
            Arrays.fill(encryptedDEKBytes, (byte) 0);


            Cipher cipherForAudio = Cipher.getInstance("AES/GCM/NoPadding");
            cipherForAudio.init(Cipher.ENCRYPT_MODE, currentSessionDEK); // Encrypt with plaintext DEK
            byte[] audioIv = cipherForAudio.getIV();
            Log.d(TAG, "RecordingService: Generated Audio IV for encryption: " + Base64.encodeToString(audioIv, Base64.NO_WRAP));

            if (audioIv == null || audioIv.length != AESUtil.GCM_IV_LENGTH) {
                throw new IOException("Failed to generate a valid IV for GCM audio encryption.");
            }

            fileOutputStream = new FileOutputStream(encryptedRecordingFile);
            fileOutputStream.write(audioIv); // Prepend IV for audio data to the file

            cipherOutputStream = new CipherOutputStream(fileOutputStream, cipherForAudio);

            mediaRecorder = new MediaRecorder();
            // ... (set up MediaRecorder as before) ...
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioEncodingBitRate(128000);
            mediaRecorder.setAudioSamplingRate(44100);
            mediaRecorder.setOutputFile(fileOutputStream.getFD());

            mediaRecorder.prepare();
            mediaRecorder.start();

            isRecording = true;
            isPaused = false;
            Log.i(TAG, "Recording started successfully. Audio File: " + encryptedRecordingFile.getAbsolutePath());
            Log.d(TAG, "Encrypted DEK generated and stored (base64 representation held by service).");


            startForeground(NOTIFICATION_ID, createNotification("Recording session..."));
            startTimeMillis = SystemClock.elapsedRealtime();
            timeWhenPausedMillis = 0;
            startAmplitudeUpdates();

        } catch (UserNotAuthenticatedException unae) {
            Log.e(TAG, "Keystore key authentication required to encrypt DEK.", unae);
            stopRecordingInternal(false, true); // encryptionSetupFailed = true
            throw new SecurityException("User authentication required for Keystore key.", unae); // Propagate as SecurityException
        }
        catch (IOException e) {
            Log.e(TAG, "MediaRecorder start/prepare failed for DEK-encrypted stream", e);
            stopRecordingInternal(false, true);
            throw e;
        } catch (SecurityException se) { // Catch other SecurityExceptions (e.g., from HIPAAKeyManager if not UserNotAuthenticatedException)
            Log.e(TAG, "SecurityException during encryption setup", se);
            stopRecordingInternal(false, true);
            throw se;
        } catch (Exception e) { // General crypto exceptions
            Log.e(TAG, "Encryption setup failed for recording (DEK or Audio)", e);
            stopRecordingInternal(false, true);
            throw new IOException("Encryption setup failed: " + e.getMessage(), e);
        }
    }

    private void stopRecordingInternal(boolean stopForeground, boolean encryptionSetupFailed) {
        Log.d(TAG, "stopRecordingInternal called. stopForeground=" + stopForeground + ", encryptionSetupFailed=" + encryptionSetupFailed);
        if (mediaRecorder != null) {
            if (isRecording || isPaused) {
                try {
                    mediaRecorder.stop();
                    Log.d(TAG, "MediaRecorder stopped.");
                } catch (RuntimeException stopException) {
                    Log.e(TAG, "RuntimeException stopping MediaRecorder: " + stopException.getMessage());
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
        }

        if (cipherOutputStream != null) {
            try {
                cipherOutputStream.close(); // Flushes and finalizes encryption
                Log.d(TAG, "CipherOutputStream closed.");
            } catch (IOException e) {
                Log.e(TAG, "Error closing CipherOutputStream", e);
            }
        }
        else if (fileOutputStream != null) {
            try {
                fileOutputStream.close();
                Log.d(TAG, "FileOutputStream closed (CipherOutputStream was null).");
            } catch (IOException e) {
                Log.e(TAG, "Error closing FileOutputStream (CipherOutputStream was null).", e);
            }
        }
        cipherOutputStream = null;
        fileOutputStream = null;

        isRecording = false;
        isPaused = false;
        startTimeMillis = 0;
        timeWhenPausedMillis = 0;

        if (stopForeground) {
            Log.d(TAG, "Stopping foreground service state.");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        }

        if (encryptionSetupFailed) {
            if (encryptedRecordingFile != null && encryptedRecordingFile.exists()) {
                Log.w(TAG, "Deleting incomplete/invalid encrypted file due to setup failure: " + encryptedRecordingFile.getAbsolutePath());
                if (!encryptedRecordingFile.delete()) {
                    Log.e(TAG, "Failed to delete invalid encrypted file: " + encryptedRecordingFile.getAbsolutePath());
                }
            }
            encryptedRecordingFile = null;
            currentEncryptedDEK_Base64 = null;
            currentSessionDEK = null;
        }
        Log.d(TAG, "stopRecordingInternal finished.");
    }

    public String getEncryptedDEK_Base64() {
        return currentEncryptedDEK_Base64;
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
                startTimeMillis = SystemClock.elapsedRealtime() - timeWhenPausedMillis;
                updateNotification("Recording session...");
                Log.i(TAG, "Recording resumed.");
                startAmplitudeUpdates();
            } catch (IllegalStateException e) {
                Log.e(TAG, "Failed to resume MediaRecorder", e);
            }
        }
    }

    public void stopRecordingAndForeground() {
        stopRecordingInternal(true, false); // false: not an encryption setup failure
    }


    public boolean isRecording() { return isRecording; }
    public boolean isPaused() { return isPaused; }

    // Renamed to reflect its nature
    public File getEncryptedRecordingFile() {
        return encryptedRecordingFile;
    }

    public long getElapsedTimeMillis() {
        if (!isRecording) return 0;
        return isPaused ? timeWhenPausedMillis : (SystemClock.elapsedRealtime() - startTimeMillis);
    }

    private void startAmplitudeUpdates() {
        if (amplitudeRunnable != null || mediaRecorder == null) return;
        amplitudeRunnable = new Runnable() {
            @Override
            public void run() {
                if (mediaRecorder != null && isRecording && !isPaused && amplitudeListener != null) {
                    try {
                        int amplitude = mediaRecorder.getMaxAmplitude();
                        amplitudeHandler.post(() -> {
                            if (amplitudeListener != null) amplitudeListener.onAmplitudeChanged(amplitude);
                        });
                        amplitudeHandler.postDelayed(this, 100);
                    } catch (IllegalStateException e) {
                        Log.e(TAG, "Amplitude Error: Recorder state changed?", e);
                        stopAmplitudeUpdates();
                    }
                } else {
                    stopAmplitudeUpdates();
                }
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

    public void setAmplitudeListener(AmplitudeListener listener) { this.amplitudeListener = listener; }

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