package com.example.therapyai.data.repository;

import android.content.Context;
import android.security.keystore.UserNotAuthenticatedException; // Important
import android.util.Base64;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.remote.TherapyApiImpl;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.HIPAAKeyManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays; // For clearing sensitive byte arrays
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.AEADBadTagException; // Important
import javax.crypto.CipherInputStream;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okio.BufferedSink; // Correct import for BufferedSink

public class RecordingRepository {
    private static final String TAG = "RecordingRepository";

    private static RecordingRepository instance;
    private final TherapyApiImpl apiImpl;
    private final EphemeralPrefs ephemeralPrefs;
    private final Gson gson;

    private RecordingRepository(TherapyApiImpl apiImpl) {
        this.ephemeralPrefs = EphemeralPrefs.getInstance();
        this.apiImpl = apiImpl;
        this.gson = new Gson();
    }

    public static synchronized void init(boolean useMockData) {
        if (instance == null) {
            instance = new RecordingRepository(TherapyApiImpl.getInstance(useMockData));
        }
    }

    public static synchronized RecordingRepository getInstance() {
        if (instance == null) {
            throw new IllegalStateException("RecordingRepository not initialized! Call init() first.");
        }
        return instance;
    }

    public interface RecordingSubmissionCallback {
        void onSuccess(SessionSubmissionResponse response);
        void onFailure(String errorMessage); // errorMessage should be user-friendly or interpretable
    }

    public interface UploadProgressCallback {
        void onProgress(int progressPercent, String statusMessage);
    }

    
    public void uploadRecordingSession(String encryptedAudioFilePath,
                                       String encryptedDekBase64, // KEK-encrypted DEK (IV + Ciphertext), Base64
                                       String patientInfo,
                                       String therapistInfo,
                                       List<NoteCard> noteCards,
                                       RecordingSubmissionCallback callback,
                                       UploadProgressCallback progressCallback) {

        File encryptedAudioFile = new File(encryptedAudioFilePath);
        SecretKey plaintextSessionDEK = null; // To hold the plaintext DEK for this operation
        byte[] plaintextDekBytes = null;      // Intermediate byte array for DEK

        try {            if (!encryptedAudioFile.exists() || encryptedAudioFile.length() <= AESUtil.GCM_IV_LENGTH) {
                Log.e(TAG, "Encrypted audio file is missing or too small: " + encryptedAudioFilePath + 
                    " (exists: " + encryptedAudioFile.exists() + ", length: " + 
                    (encryptedAudioFile.exists() ? encryptedAudioFile.length() : "N/A") + ")");
                callback.onFailure("Encrypted audio file not found or is invalid.");
                logAuditEvent("SESSION_UPLOAD_ERROR_FILE", "Encrypted file missing/invalid: " + encryptedAudioFilePath);
                return;
            }
            if (encryptedDekBase64 == null || encryptedDekBase64.isEmpty()) {
                Log.e(TAG, "Encrypted Data Encryption Key (DEK) is missing.");
                callback.onFailure("Session encryption key is missing.");
                logAuditEvent("SESSION_UPLOAD_ERROR_DEK", "Encrypted DEK missing.");
                return;
            }

            Log.i(TAG, "Preparing to upload session. Audio File: " + encryptedAudioFile.getAbsolutePath() + ", Size: " + encryptedAudioFile.length());
            Log.d(TAG, "Encrypted DEK (b64 prefix for log): " + (encryptedDekBase64.length() > 16 ? encryptedDekBase64.substring(0,16) : encryptedDekBase64));

            // --- 1. Decrypt the DEK using KEK from Keystore ---
            SecretKey kek = HIPAAKeyManager.getOrCreateKey(); // This can throw UserNotAuthenticatedException

            byte[] combinedIvAndEncryptedDek = Base64.decode(encryptedDekBase64, Base64.NO_WRAP);
            plaintextDekBytes = AESUtil.decryptAesGcm(combinedIvAndEncryptedDek, kek); // Can throw AEADBadTagException
            plaintextSessionDEK = new SecretKeySpec(plaintextDekBytes, "AES");
            Log.d(TAG, "DEK decrypted successfully using KEK. Plaintext DEK Hash: " + Arrays.hashCode(plaintextDekBytes));

            // --- Final reference for lambda requires effectively final ---
            final SecretKey finalPlaintextDEK = plaintextSessionDEK;

            RequestBody requestFile = new RequestBody() {
                @Nullable
                @Override
                public MediaType contentType() {
                    return MediaType.parse("application/octet-stream"); // Standard for binary file
                }

                // We don't know the decrypted content length beforehand easily for streaming
                @Override
                public long contentLength() {
                    return -1; // Chunked transfer will be used by OkHttp
                }                
                @Override
                public void writeTo(@NonNull BufferedSink sink) throws IOException {
                    if (!encryptedAudioFile.exists()) { // Double check file existence
                        Log.e(TAG, "FATAL: Encrypted audio file disappeared before writeTo: " + encryptedAudioFile.getAbsolutePath());
                        throw new IOException("Source audio file disappeared: " + encryptedAudioFile.getName());
                    }
                    Log.d(TAG, "Starting to stream and decrypt audio file for upload...");
                    
                    // Calculate progress based on encrypted file size (approximation)
                    long encryptedFileSize = encryptedAudioFile.length();
                    long estimatedDecryptedSize = Math.max(encryptedFileSize - AESUtil.GCM_IV_LENGTH, 0);
                    
                    if (progressCallback != null) {
                        progressCallback.onProgress(0, "Starting upload...");
                    }
                    
                    try (FileInputStream fis = new FileInputStream(encryptedAudioFile);
                         CipherInputStream cis = AESUtil.createDecryptingInputStream(fis, finalPlaintextDEK)) {
                        // AESUtil.createDecryptingInputStream reads the audio IV from 'fis'

                        byte[] buffer = new byte[8192]; // 8KB buffer
                        int bytesRead;
                        long totalBytesStreamed = 0;
                        long lastProgressUpdate = 0;
                        
                        while ((bytesRead = cis.read(buffer)) != -1) {
                            sink.write(buffer, 0, bytesRead);
                            totalBytesStreamed += bytesRead;
                            
                            // Update progress every 32KB or 5% increments to avoid too frequent updates
                            if (progressCallback != null && 
                                (totalBytesStreamed - lastProgressUpdate >= 32768 || 
                                 totalBytesStreamed - lastProgressUpdate >= estimatedDecryptedSize * 0.05)) {
                                
                                int progressPercent = estimatedDecryptedSize > 0 ? 
                                    (int) Math.min(95, (totalBytesStreamed * 100) / estimatedDecryptedSize) : 50;
                                progressCallback.onProgress(progressPercent, 
                                    "Uploading... " + formatBytes(totalBytesStreamed) + " sent");
                                lastProgressUpdate = totalBytesStreamed;
                            }
                        }
                        sink.flush(); // Ensure all data from buffer is written to sink
                        
                        if (progressCallback != null) {
                            progressCallback.onProgress(95, "Upload complete, processing...");
                        }
                        
                        Log.i(TAG, "Finished streaming decrypted audio. Total bytes streamed: " + totalBytesStreamed);
                        if (totalBytesStreamed == 0 && encryptedAudioFile.length() > AESUtil.GCM_IV_LENGTH) {
                            Log.w(TAG, "Warning: Streamed 0 bytes of decrypted data, but encrypted file was not empty after IV.");
                        } else if (totalBytesStreamed == 0 && encryptedAudioFile.length() <= AESUtil.GCM_IV_LENGTH) {
                            Log.w(TAG, "Warning: Streamed 0 bytes of decrypted data, encrypted file was likely only IV or empty.");
                        }
                    } catch (AEADBadTagException ate) {
                        Log.e(TAG, "AEAD authentication failed during audio decryption - possible file corruption or wrong key", ate);
                        throw new IOException("Audio file authentication failed during decryption: " + ate.getMessage(), ate);
                    } catch (Exception e) { // Catch general exceptions from crypto or IO during streaming
                        Log.e(TAG, "Error during streaming and decryption of audio for upload.", e);
                        // Propagate as IOException to OkHttp to signal failure
                        throw new IOException("Audio decryption or streaming failed: " + e.getMessage(), e);
                    }
                }
            };

            // Generate a unique file name for the server
            String originalFileName = "session_audio_" + UUID.randomUUID().toString() + ".m4a"; // Assuming m4a is the underlying format
            MultipartBody.Part filePart = MultipartBody.Part.createFormData("audio_file", originalFileName, requestFile);

            String metadataJson = prepareMetadata(noteCards, patientInfo, therapistInfo);
            RequestBody metadataBody = RequestBody.create(MediaType.parse("application/json"), metadataJson);

            String token = ephemeralPrefs.getSessionToken();
            if (token == null || token.isEmpty()) {
                callback.onFailure("User session token is missing. Please log in again.");
                logAuditEvent("SESSION_UPLOAD_ERROR_AUTH", "Missing session token.");
                return; // Do not proceed
            }

            apiImpl.uploadSessionData(
                    token,
                    filePart,
                    metadataBody,
                    new TherapyApiImpl.ApiCallback<SessionSubmissionResponse>() {                        @Override
                        public void onSuccess(SessionSubmissionResponse result) {
                            Log.i(TAG, "Session upload (DEK decrypted stream) successful. Session ID: " + result.getSessionId());
                            logAuditEvent("SESSION_UPLOAD_SUCCESS", "Session ID: " + result.getSessionId());
                            if (progressCallback != null) {
                                progressCallback.onProgress(100, "Upload completed successfully!");
                            }
                            callback.onSuccess(result);
                            // File cleanup is handled by SessionHostActivity after success dialog
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "Session upload (DEK decrypted stream) API call failed. Error: " + error);
                            logAuditEvent("SESSION_UPLOAD_FAILURE_API", "API Error: " + error);
                            if (progressCallback != null) {
                                progressCallback.onProgress(0, "Upload failed: " + error);
                            }
                            callback.onFailure("Upload failed: " + error);
                            // File cleanup is NOT done here on failure, allowing for retry. SessionHostActivity handles cleanup.
                        }
                    });

        } catch (UserNotAuthenticatedException unae) {
            Log.e(TAG, "Keystore key authentication required to decrypt DEK.", unae);
            // This specific message is crucial for SessionHostActivity to trigger re-auth
            callback.onFailure("Key authentication required: User not authenticated for Keystore key operation.");
            logAuditEvent("SESSION_UPLOAD_ERROR_KEK_AUTH", unae.getMessage());
        } catch (AEADBadTagException ae) {
            Log.e(TAG, "AEADBadTagException while decrypting DEK. Likely KEK auth issue, corrupted DEK, or wrong key.", ae);
            // This also often indicates an issue with the KEK (e.g., auth expired, or key changed/invalidated)
            callback.onFailure("Key authentication error or session key corrupt: AEADBadTagException.");
            logAuditEvent("SESSION_UPLOAD_ERROR_DEK_DECRYPT_AEAD", ae.getMessage());
        } catch (Exception e) { // Catch other general exceptions during setup
            Log.e(TAG, "General error during upload preparation (DEK decryption or initial setup).", e);
            callback.onFailure("Error preparing upload: " + e.getMessage());
            logAuditEvent("SESSION_UPLOAD_PREPARATION_ERROR_GENERAL", e.getMessage());
        } finally {
            // Securely clear the plaintext DEK bytes from memory
            if (plaintextDekBytes != null) {
                Arrays.fill(plaintextDekBytes, (byte) 0);
                Log.d(TAG, "Plaintext DEK bytes cleared from repository memory.");
            }
            // The SecretKey object plaintextSessionDEK will be garbage collected.
        }
    }

    // Overloaded method for backward compatibility
    public void uploadRecordingSession(String encryptedAudioFilePath,
                                       String encryptedDekBase64,
                                       String patientInfo,
                                       String therapistInfo,
                                       List<NoteCard> noteCards,
                                       RecordingSubmissionCallback callback) {
        uploadRecordingSession(encryptedAudioFilePath, encryptedDekBase64, patientInfo, 
                             therapistInfo, noteCards, callback, null);
    }

    private String prepareMetadata(List<NoteCard> noteCards, String patientData, String therapistData) {
        JsonObject metadata = new JsonObject();
        JsonArray generalNotesArray = new JsonArray();
        JsonArray timedNotesArray = new JsonArray();
        String summaryContent = "";

        for (NoteCard card : noteCards) {
            if ("Summary".equals(card.getTitle())) {
                summaryContent = card.getContent() != null ? card.getContent() : "";
            } else if (card.getTimestamp() != null && !card.getTimestamp().isEmpty()) {
                JsonObject noteObject = new JsonObject();
                noteObject.addProperty("timestamp", card.getTimestamp());
                noteObject.addProperty("content", card.getContent() != null ? card.getContent() : "");
                timedNotesArray.add(noteObject);
            } else { // General note without specific timestamp
                JsonObject noteObject = new JsonObject();
                // noteObject.addProperty("title", card.getTitle()); // Optionally include title if distinct
                noteObject.addProperty("content", card.getContent() != null ? card.getContent() : "");
                generalNotesArray.add(noteObject);
            }
        }          SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault());
        String currentDate = sdf.format(new Date());// Parse therapist data from malformed JSON string to proper JSON object
        JsonObject therapistObject = parseActorData(therapistData, "therapist");
        JsonObject patientObject = parseActorData(patientData, "patient");

        metadata.addProperty("therapist", therapistObject.toString());
        metadata.addProperty("patient", patientObject.toString());
        metadata.addProperty("session_date", currentDate);
        metadata.addProperty("summary", summaryContent);
        if (generalNotesArray.size() > 0) metadata.add("general_notes", generalNotesArray);
        if (timedNotesArray.size() > 0) metadata.add("timed_notes", timedNotesArray);
        // Add app version, device info, etc. if needed
        // metadata.addProperty("app_version", BuildConfig.VERSION_NAME);

        return gson.toJson(metadata);
    }

    private void logAuditEvent(String eventType, String details) {
        String userId = ephemeralPrefs.getUserId();
        Log.i("AUDIT_EVENT", eventType + " - User: " + (userId != null ? userId : "UNKNOWN") + " - Details: " + details);
    }

    /**
     * Format bytes into human readable format
     */
    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        else if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        else if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        else return String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    /**
     * Parse malformed JSON string data from SessionManager/FormFragment into proper JSON object
     * Input format: "{id: value, name: value, email: value, ...}"
     * Output: proper JSON object with string values
     */
    private JsonObject parseActorData(String malformedJsonString, String actorType) {
        JsonObject actorObject = new JsonObject();
        
        try {
            // Remove surrounding braces and split by commas
            String content = malformedJsonString.trim();
            if (content.startsWith("{") && content.endsWith("}")) {
                content = content.substring(1, content.length() - 1);
            }
            
            // Split by comma and parse key-value pairs
            String[] pairs = content.split(",\\s*");
            for (String pair : pairs) {
                String[] keyValue = pair.split(":\\s*", 2);
                if (keyValue.length == 2) {
                    String key = keyValue[0].trim();
                    String value = keyValue[1].trim();
                    
                    // Remove any quotes from key
                    if (key.startsWith("\"") && key.endsWith("\"")) {
                        key = key.substring(1, key.length() - 1);
                    }
                    
                    // Remove any quotes from value
                    if (value.startsWith("\"") && value.endsWith("\"")) {
                        value = value.substring(1, value.length() - 1);
                    }
                    
                    actorObject.addProperty(key, value);
                }
            }
            
            Log.d(TAG, "Parsed " + actorType + " data: " + actorObject.toString());
            
        } catch (Exception e) {
            Log.e(TAG, "Error parsing " + actorType + " data: " + malformedJsonString, e);
            // Fallback: create minimal object
            actorObject.addProperty("id", "unknown");
            actorObject.addProperty("name", "Unknown");
            actorObject.addProperty("error", "Failed to parse: " + e.getMessage());
        }
        
        return actorObject;
    }
}