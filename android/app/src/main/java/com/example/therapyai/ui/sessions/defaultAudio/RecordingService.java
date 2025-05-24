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
import android.security.keystore.UserNotAuthenticatedException; // Important
import android.util.Base64;
import android.util.Log;
import androidx.core.app.NotificationCompat;

import com.example.therapyai.R;
import com.example.therapyai.ui.sessions.session.SessionHostActivity;
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.HIPAAKeyManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.SecureRandom; // For explicit IV generation if needed
import java.util.Arrays; // For clearing sensitive byte arrays
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
// No GCMParameterSpec needed here if CipherOutputStream handles it with Cipher object

public class RecordingService extends Service {

    private static final String TAG = "RecordingService";
    private static final String CHANNEL_ID = "RecordingServiceChannel";
    private static final int NOTIFICATION_ID = 1;

    private final IBinder binder = new LocalBinder();
    private MediaRecorder mediaRecorder;    // --- Encryption Specific ---
    private File rawRecordingFile;                  // Temporary raw audio file
    private File encryptedRecordingFile;            // Final encrypted audio file
    private SecretKey currentSessionDEK_plaintext = null; // Plaintext DEK for audio encryption
    private String currentEncryptedDEK_b64 = null;   // KEK-encrypted DEK, base64 encoded
    // --- End Encryption Specific ---

    private volatile boolean isRecording = false;
    private volatile boolean isPaused = false;

    private Handler amplitudeHandler;
    private Runnable amplitudeRunnable;
    private AmplitudeListener amplitudeListener;

    private long startTimeMillis = 0;
    private long timeWhenPausedMillis = 0;

    // Executor for potential cleanup tasks if needed, though not strictly used in this flow for AESUtil.secureDelete
    private ExecutorService executorService = Executors.newSingleThreadExecutor();


    public interface AmplitudeListener {
        void onAmplitudeChanged(int amplitude);
    }

    public class LocalBinder extends Binder {
        RecordingService getService() {
            return RecordingService.this;
        }
    }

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
        // If service is killed, it will be restarted.
        // We don't want it to auto-start recording, state managed by client.
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        Log.d(TAG, "onBind");
        return binder;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.d(TAG, "onUnbind");
        return true; // Allow re-binding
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
        // Ensure recording is stopped and resources are cleaned up
        stopRecordingInternal(true, false); // stopForeground=true, encryptionSetupFailed=false (normal shutdown)

        if (!executorService.isShutdown()) {
            executorService.shutdown();
        }
        clearSensitiveKeys();
        Log.d(TAG,"RecordingService onDestroy finished.");
    }

    private void clearSensitiveKeys() {
        if (currentSessionDEK_plaintext != null) {
            // Overwrite plaintext DEK bytes if accessible, otherwise just nullify
            // For SecretKey objects, nullifying is the primary way if bytes aren't directly held.
            currentSessionDEK_plaintext = null;
            Log.d(TAG, "Plaintext DEK cleared from service memory.");
        }
        currentEncryptedDEK_b64 = null; // This is already encrypted, but good practice
    }
    /**
     * Starts the recording process with post-recording encryption.
     * 1. Generates a Data Encryption Key (DEK).
     * 2. Encrypts the DEK with a Key Encryption Key (KEK) from Android Keystore.
     * 3. Stores the encrypted DEK (Base64) to be retrieved later.
     * 4. Records audio to temporary file, then encrypts it with the plaintext DEK.
     *
     * @throws IOException If file operations or MediaRecorder setup fails.
     * @throws SecurityException If KEK access requires user authentication and it's not provided,
     *                           or other security issues arise during key generation/encryption.
     */
    public void startRecording() throws IOException, SecurityException {
        if (isRecording) {
            Log.w(TAG, "startRecording called but already recording.");
            return;
        }
        Log.i(TAG, "Attempting to start recording with encryption...");

        // --- Key Generation and Encryption ---
        byte[] dekBytesPlain = null;
        byte[] kekEncryptedDekWithIv = null;

        try {
            // 1. Generate plaintext DEK for this session
            currentSessionDEK_plaintext = AESUtil.generateRandomAesKey();
            dekBytesPlain = currentSessionDEK_plaintext.getEncoded(); // Get bytes for encryption
            Log.d(TAG, "Plaintext DEK generated for audio encryption. Hash: " + Arrays.hashCode(dekBytesPlain));

            // 2. Get KEK from Android Keystore
            SecretKey kek = HIPAAKeyManager.getOrCreateKey(); // This can throw UserNotAuthenticatedException

            // 3. Encrypt plaintext DEK with KEK (AES/GCM will prepend its own IV)
            kekEncryptedDekWithIv = AESUtil.encryptAesGcm(dekBytesPlain, kek);
            currentEncryptedDEK_b64 = Base64.encodeToString(kekEncryptedDekWithIv, Base64.NO_WRAP);
            Log.d(TAG, "DEK encrypted with KEK. Encrypted DEK (b64 prefix): " + (currentEncryptedDEK_b64.length() > 16 ? currentEncryptedDEK_b64.substring(0,16) : currentEncryptedDEK_b64));

            // --- File and MediaRecorder Setup ---
            rawRecordingFile = new File(getCacheDir(), "raw_audio_" + System.currentTimeMillis() + ".m4a");
            encryptedRecordingFile = new File(getCacheDir(), "enc_audio_" + System.currentTimeMillis() + ".aes");

            // Clean up any existing files
            if (rawRecordingFile.exists() && !rawRecordingFile.delete()) {
                Log.w(TAG, "Could not delete existing temp raw file: " + rawRecordingFile.getName());
            }
            if (encryptedRecordingFile.exists() && !encryptedRecordingFile.delete()) {
                Log.w(TAG, "Could not delete existing temp encrypted file: " + encryptedRecordingFile.getName());
            }

            mediaRecorder = new MediaRecorder();
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); // AAC in MP4 container
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioChannels(1); // Mono
            mediaRecorder.setAudioEncodingBitRate(128000); // 128 kbps
            mediaRecorder.setAudioSamplingRate(44100); // 44.1 kHz

            // Record to temporary unencrypted file first
            mediaRecorder.setOutputFile(rawRecordingFile.getAbsolutePath());

            mediaRecorder.prepare();
            mediaRecorder.start();

            isRecording = true;
            isPaused = false;
            Log.i(TAG, "Recording started. Raw audio -> " + rawRecordingFile.getAbsolutePath());

            startForeground(NOTIFICATION_ID, createNotification(getString(R.string.status_recording)));
            startTimeMillis = SystemClock.elapsedRealtime();
            timeWhenPausedMillis = 0;
            startAmplitudeUpdates();

        } catch (UserNotAuthenticatedException unae) {
            Log.e(TAG, "Keystore key authentication required (likely for KEK).", unae);
            stopRecordingInternal(false, true); // encryptionSetupFailed = true
            clearSensitiveKeys();
            throw new SecurityException("User authentication required for Keystore key.", unae);
        } catch (Exception e) { // Includes IOException, GeneralSecurityException
            Log.e(TAG, "Failed to start recording or encryption setup.", e);
            stopRecordingInternal(false, true); // encryptionSetupFailed = true
            clearSensitiveKeys();
            if (e instanceof IOException) throw (IOException) e;
            throw new SecurityException("Encryption setup or recording start failed: " + e.getMessage(), e);
        } finally {
            // Securely clear intermediate byte arrays
            if (dekBytesPlain != null) Arrays.fill(dekBytesPlain, (byte) 0);
            if (kekEncryptedDekWithIv != null) Arrays.fill(kekEncryptedDekWithIv, (byte) 0);
        }
    }
    private void stopRecordingInternal(boolean stopForegroundService, boolean encryptionSetupFailed) {
        Log.d(TAG, "stopRecordingInternal called. stopForeground=" + stopForegroundService + ", encryptionSetupFailed=" + encryptionSetupFailed);

        if (mediaRecorder != null) {
            if (isRecording || isPaused) { // Only stop if it was actually started/paused
                try {
                    mediaRecorder.stop();
                    Log.d(TAG, "MediaRecorder stopped.");
                } catch (RuntimeException e) { // MediaRecorder.stop() can throw RuntimeException
                    Log.e(TAG, "Error stopping MediaRecorder: " + e.getMessage());
                    // Continue cleanup
                }
            }
            mediaRecorder.reset();
            mediaRecorder.release();
            Log.d(TAG, "MediaRecorder reset and released.");
            mediaRecorder = null;
        }        // If recording was successful and we have both files, encrypt the raw file
        if (!encryptionSetupFailed && rawRecordingFile != null && rawRecordingFile.exists() && 
            currentSessionDEK_plaintext != null && encryptedRecordingFile != null) {
            try {
                Log.d(TAG, "Encrypting raw audio file...");
                AESUtil.encryptFile(rawRecordingFile, encryptedRecordingFile, currentSessionDEK_plaintext);
                Log.d(TAG, "Audio file encrypted successfully.");
                
                // Validate the encryption worked
                if (validateEncryptedRecording()) {
                    Log.i(TAG, "Encryption validation passed.");
                } else {
                    Log.e(TAG, "Encryption validation failed - treating as encryption error");
                    throw new Exception("Encrypted file validation failed");
                }
                
                // Securely delete the raw file
                AESUtil.secureDelete(rawRecordingFile);
                rawRecordingFile = null;
            } catch (Exception e) {
                Log.e(TAG, "Failed to encrypt audio file", e);
                // Clean up both files on encryption failure
                if (rawRecordingFile != null && rawRecordingFile.exists()) {
                    AESUtil.secureDelete(rawRecordingFile);
                }
                if (encryptedRecordingFile != null && encryptedRecordingFile.exists()) {
                    AESUtil.secureDelete(encryptedRecordingFile);
                }
                encryptedRecordingFile = null;
                rawRecordingFile = null;
            }
        }

        isRecording = false;
        isPaused = false;
        stopAmplitudeUpdates();
        // startTimeMillis and timeWhenPausedMillis are reset when starting or by explicit clear.

        if (stopForegroundService) {
            Log.d(TAG, "Stopping foreground service state.");
            stopForeground(true); // True removes notification
        }

        if (encryptionSetupFailed) {
            Log.w(TAG, "Encryption setup failed. Cleaning up potentially incomplete/invalid files.");
            if (rawRecordingFile != null && rawRecordingFile.exists()) {
                Log.d(TAG,"Deleting raw file due to encryption setup failure: " + rawRecordingFile.getAbsolutePath());
                AESUtil.secureDelete(rawRecordingFile); // Use secure delete
            }
            if (encryptedRecordingFile != null && encryptedRecordingFile.exists()) {
                Log.d(TAG,"Deleting encrypted file due to encryption setup failure: " + encryptedRecordingFile.getAbsolutePath());
                AESUtil.secureDelete(encryptedRecordingFile); // Use secure delete
            }
            encryptedRecordingFile = null;
            rawRecordingFile = null;
            // Sensitive keys (currentSessionDEK_plaintext, currentEncryptedDEK_b64)
            // should be cleared by the caller (startRecording) or onDestroy.
            // Here, we ensure currentEncryptedDEK_b64 is nulled if it was an encryption setup failure.
            currentEncryptedDEK_b64 = null;
            currentSessionDEK_plaintext = null; // Also clear plaintext DEK
        }
        // Do not clear currentSessionDEK_plaintext here if not an encryption setup failure,
        // as it might be needed briefly by the client after stopping.
        // However, currentEncryptedDEK_b64 should remain available if recording was successful.
    }

    public void pauseRecording() {
        if (!isRecording || isPaused || mediaRecorder == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder.pause();
                isPaused = true;
                timeWhenPausedMillis = SystemClock.elapsedRealtime() - startTimeMillis;
                updateNotification(getString(R.string.status_paused));
                Log.i(TAG, "Recording paused.");
                stopAmplitudeUpdates();
            } catch (IllegalStateException e) {
                Log.e(TAG, "Failed to pause MediaRecorder", e);
            }
        } else {
            Log.w(TAG, "Pause functionality requires Android N+");
            // For older versions, you might just stop amplitude updates and visually indicate pause.
        }
    }

    public void resumeRecording() {
        if (!isRecording || !isPaused || mediaRecorder == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder.resume();
                isPaused = false;
                startTimeMillis = SystemClock.elapsedRealtime() - timeWhenPausedMillis; // Adjust start time
                updateNotification(getString(R.string.status_recording));
                Log.i(TAG, "Recording resumed.");
                startAmplitudeUpdates();
            } catch (IllegalStateException e) {
                Log.e(TAG, "Failed to resume MediaRecorder", e);
            }
        } else {
            Log.w(TAG, "Resume functionality requires Android N+");
        }
    }

    /**
     * Stops recording and the foreground service.
     * The encrypted file and encrypted DEK remain available.
     * Plaintext DEK is cleared after this call if not needed by client.
     */
    public void stopRecordingAndForeground() {
        Log.i(TAG, "Stopping recording and foreground service.");
        stopRecordingInternal(true, false); // stopForeground=true, not an encryptionSetupFailure
        // The plaintext DEK (currentSessionDEK_plaintext) is NOT cleared here.
        // It's assumed the client (AudioRecordFragment) has retrieved the encrypted file path
        // and encrypted DEK. The plaintext DEK will be cleared when the service is fully unbound/destroyed
        // or if a new recording starts.
    }


    public boolean isRecording() { return isRecording; }
    public boolean isPaused() { return isPaused; }

    public File getEncryptedRecordingFile() {
        return encryptedRecordingFile;
    }

    /**
     * @return The Base64 encoded (IV + KEK-encrypted DEK). Null if not generated or error.
     */
    public String getEncryptedDEK_Base64() {
        return currentEncryptedDEK_b64;
    }

    public long getElapsedTimeMillis() {
        if (!isRecording && startTimeMillis == 0) return 0; // Not started or explicitly stopped and reset
        if (!isRecording && startTimeMillis != 0) return timeWhenPausedMillis; // Was paused then stopped
        return isPaused ? timeWhenPausedMillis : (SystemClock.elapsedRealtime() - startTimeMillis);
    }

    private void startAmplitudeUpdates() {
        if (amplitudeRunnable != null) return; // Already running
        amplitudeRunnable = new Runnable() {
            @Override
            public void run() {
                if (mediaRecorder != null && isRecording && !isPaused && amplitudeListener != null) {
                    try {
                        int amplitude = mediaRecorder.getMaxAmplitude();
                        amplitudeHandler.post(() -> {
                            if (amplitudeListener != null) amplitudeListener.onAmplitudeChanged(amplitude);
                        });
                        amplitudeHandler.postDelayed(this, 100); // Update rate
                    } catch (IllegalStateException e) {
                        Log.e(TAG, "Amplitude Error: Recorder state likely changed or released.", e);
                        stopAmplitudeUpdates(); // Stop if error
                    }
                } else {
                    stopAmplitudeUpdates(); // Stop if conditions not met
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
        Intent notificationIntent = new Intent(this, SessionHostActivity.class); // Or your main app activity
        notificationIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP); // Resume existing or create new
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name)) // Or specific title
                .setContentText(text)
                .setSmallIcon(R.drawable.baseline_mic_24) // Ensure this icon exists
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build();
    }

    private void updateNotification(String text) {
        Notification notification = createNotification(text);
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, notification);
        }
    }

    /**
     * Validates that the encrypted recording can be decrypted.
     * This should be called after stopRecordingInternal to verify the encryption worked.
     * @return true if the encrypted file can be decrypted successfully
     */
    public boolean validateEncryptedRecording() {
        if (encryptedRecordingFile == null || !encryptedRecordingFile.exists() || currentSessionDEK_plaintext == null) {
            Log.e(TAG, "Cannot validate: encrypted file or DEK is missing");
            return false;
        }
        
        File tempDecryptedFile = null;
        try {
            tempDecryptedFile = new File(getCacheDir(), "validation_decrypt_" + System.currentTimeMillis() + ".tmp");
            AESUtil.decryptFile(encryptedRecordingFile, tempDecryptedFile, currentSessionDEK_plaintext);
            
            if (tempDecryptedFile.exists() && tempDecryptedFile.length() > 0) {
                Log.d(TAG, "Validation successful: Encrypted file can be decrypted. Decrypted size: " + tempDecryptedFile.length());
                return true;
            } else {
                Log.e(TAG, "Validation failed: Decrypted file is empty or doesn't exist");
                return false;
            }
        } catch (Exception e) {
            Log.e(TAG, "Validation failed: Cannot decrypt encrypted recording", e);
            return false;
        } finally {
            if (tempDecryptedFile != null && tempDecryptedFile.exists()) {
                AESUtil.secureDelete(tempDecryptedFile);
            }
        }
    }

    /**
     * Provides diagnostic information about the current recording state.
     * Useful for debugging encryption issues.
     */
    public String getDiagnosticInfo() {
        StringBuilder info = new StringBuilder();
        info.append("RecordingService Diagnostic Info:\n");
        info.append("- isRecording: ").append(isRecording).append("\n");
        info.append("- isPaused: ").append(isPaused).append("\n");
        info.append("- rawRecordingFile: ").append(rawRecordingFile != null ? rawRecordingFile.getAbsolutePath() : "null");
        if (rawRecordingFile != null) {
            info.append(" (exists: ").append(rawRecordingFile.exists()).append(", size: ");
            info.append(rawRecordingFile.exists() ? rawRecordingFile.length() : "N/A").append(")");
        }
        info.append("\n");
        info.append("- encryptedRecordingFile: ").append(encryptedRecordingFile != null ? encryptedRecordingFile.getAbsolutePath() : "null");
        if (encryptedRecordingFile != null) {
            info.append(" (exists: ").append(encryptedRecordingFile.exists()).append(", size: ");
            info.append(encryptedRecordingFile.exists() ? encryptedRecordingFile.length() : "N/A").append(")");
        }
        info.append("\n");
        info.append("- currentSessionDEK_plaintext: ").append(currentSessionDEK_plaintext != null ? "present" : "null").append("\n");
        info.append("- currentEncryptedDEK_b64: ").append(currentEncryptedDEK_b64 != null ? "present (length: " + currentEncryptedDEK_b64.length() + ")" : "null").append("\n");
        return info.toString();
    }
}