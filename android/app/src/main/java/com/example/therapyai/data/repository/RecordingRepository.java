package com.example.therapyai.data.repository;

import android.util.Log;

import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.remote.TherapyApiImpl;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.HIPAAKeyManager;
import com.google.gson.Gson; // For easier JSON creation in metadata
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;


import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.SecretKey;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;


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
            throw new IllegalStateException("RecordingRepository not initialized!");
        }
        return instance;
    }

    public interface RecordingSubmissionCallback {
        void onSuccess(SessionSubmissionResponse response);
        void onFailure(String errorMessage);
    }

    /**
     * Encrypts and uploads a recording session with notes.
     * Handles cleanup of temporary files.
     *
     * @param rawAudioFilePath Path to the original unencrypted audio file.
     * @param noteCards        List of notes (including potential summary).
     * @param callback         Callback for success/failure.
     */
    public void uploadRecordingSession(String rawAudioFilePath,
                                       List<NoteCard> noteCards,
                                       RecordingSubmissionCallback callback) {

        File originalFile = new File(rawAudioFilePath);
        File encryptedFile = null; // Keep track of the encrypted file for cleanup
        String encryptedFilePath = null;

        try {
            if (!originalFile.exists() || originalFile.length() == 0) {
                Log.e(TAG, "Original audio file is missing or empty: " + rawAudioFilePath);
                callback.onFailure("Audio file not found or is empty.");
                logAuditEvent("SESSION_UPLOAD_ERROR", "Original file missing/empty: " + rawAudioFilePath);
                return;
            }
            Log.d(TAG, "Original file size: " + originalFile.length());

            encryptedFilePath = TherapyAIApp.getInstance().getCacheDir().getAbsolutePath() + "/enc_" + UUID.randomUUID().toString() + ".aes";
            encryptedFile = new File(encryptedFilePath);
            Log.d(TAG, "Encrypting to: " + encryptedFilePath);


            SecretKey sessionKey = HIPAAKeyManager.getOrCreateKey(); // May prompt for auth if needed

            AESUtil.encryptFile(originalFile, encryptedFile, sessionKey);
            Log.d(TAG, "File encrypted successfully. Encrypted size: " + encryptedFile.length());

            if (!encryptedFile.exists() || encryptedFile.length() == 0) {
                throw new IOException("Encrypted file was not created or is empty.");
            }

            // Prepare Multipart Request Parts
            RequestBody requestFile = RequestBody.create(MediaType.parse("application/octet-stream"), encryptedFile);
            MultipartBody.Part filePart = MultipartBody.Part.createFormData("audio_file", encryptedFile.getName(), requestFile);

            String sessionId = UUID.randomUUID().toString();
            String metadataJson = prepareMetadata(noteCards, sessionId);
            RequestBody metadataBody = RequestBody.create(MediaType.parse("application/json"), metadataJson);
            Log.d(TAG, "Metadata JSON: " + metadataJson);


            String token = ephemeralPrefs.getSessionToken();
            if (token == null) {
                throw new IllegalStateException("User session token is missing. Cannot upload.");
            }
            String authTokenHeader = "Bearer " + token;


            Log.d(TAG, "Initiating API call to upload session...");
            final File finalEncryptedFile = encryptedFile;
            apiImpl.uploadSessionData(
                    authTokenHeader, // Pass the full header
                    filePart,
                    metadataBody,
                    new TherapyApiImpl.ApiCallback<SessionSubmissionResponse>() {
                        @Override
                        public void onSuccess(SessionSubmissionResponse result) {
                            Log.i(TAG, "Session upload successful for session ID: " + sessionId);
                            logAuditEvent("SESSION_UPLOAD_SUCCESS", "Session ID: " + sessionId);
                            callback.onSuccess(result);
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "Session upload failed for session ID: " + sessionId + " - Error: " + error);
                            logAuditEvent("SESSION_UPLOAD_FAILURE", "Session ID: " + sessionId + ", Error: " + error);
                            callback.onFailure("Upload failed: " + error);
                        }
                    });

        } catch (Exception e) {
            Log.e(TAG, "Error during upload preparation or execution", e);
            callback.onFailure("Error preparing upload: " + e.getMessage());
            logAuditEvent("SESSION_UPLOAD_PREPARATION_ERROR", e.getMessage());

        } finally {
            // --- CRITICAL CLEANUP ---
            // Always attempt to delete both the original and encrypted files

            if (originalFile.exists()) {
                Log.d(TAG, "Cleaning up original file: " + originalFile.getAbsolutePath());
                AESUtil.secureDelete(originalFile);
            } else {
                Log.w(TAG, "Original file cleanup skipped, file did not exist: " + originalFile.getAbsolutePath());
            }

            // Delete temporary encrypted file
            if (encryptedFile != null && encryptedFile.exists()) {
                Log.d(TAG, "Cleaning up encrypted file: " + encryptedFile.getAbsolutePath());
                if (!encryptedFile.delete()) {
                    Log.w(TAG, "Failed to delete temporary encrypted file: " + encryptedFile.getAbsolutePath());
                }
            } else if (encryptedFilePath != null) {
                Log.w(TAG, "Encrypted file cleanup skipped, file did not exist: " + encryptedFilePath);
            }
            Log.d(TAG,"File cleanup finished.");
        }
    }

    /**
     * Creates a JSON string containing metadata using Gson.
     */
    private String prepareMetadata(List<NoteCard> noteCards, String sessionId) {
        JsonObject metadata = new JsonObject();
        JsonArray notesArray = new JsonArray();
        String summaryContent = "";

        // Separate notes and summary
        for (NoteCard card : noteCards) {
            if ("Summary".equals(card.getTitle())) {
                summaryContent = card.getContent() != null ? card.getContent() : "";
            } else {
                JsonObject noteObject = new JsonObject();
                noteObject.addProperty("title", card.getTitle());
                noteObject.addProperty("timestamp", card.getTimestamp()); // Can be empty string
                noteObject.addProperty("content", card.getContent());
                noteObject.addProperty("original_index", card.getIndex()); // Include original index if useful backend
                notesArray.add(noteObject);
            }
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        String currentDatetime = sdf.format(new Date());

        metadata.addProperty("session_id", sessionId);
        metadata.addProperty("user_id", ephemeralPrefs.getUserId()); // Get current user ID
        metadata.addProperty("therapist_id", ephemeralPrefs.getUserId()); // Assuming therapist is the uploader
        metadata.addProperty("patient_id", "UNKNOWN_IN_THIS_FLOW"); // Patient ID needs to come from FormActivity! Add to RecordingData if needed.
        metadata.addProperty("timestamp", currentDatetime);
        metadata.addProperty("file_encryption", "AES-GCM-256"); // Standard GCM used
        metadata.addProperty("summary", summaryContent);
        metadata.add("notes", notesArray); // Add the JSON array of notes

        return gson.toJson(metadata);
    }


    // escape method no longer needed if using Gson

    private void logAuditEvent(String eventType, String details) {
        String userId = ephemeralPrefs.getUserId();
        Log.i("AUDIT_EVENT", eventType + " - User: " + (userId != null ? userId : "UNKNOWN") + " - Details: " + details);
        // TODO: Implement actual remote logging later via apiImpl
        // apiImpl.logAuditEvent(....);
    }
}
