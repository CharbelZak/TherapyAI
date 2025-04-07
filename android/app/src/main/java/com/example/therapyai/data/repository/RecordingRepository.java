package com.example.therapyai.data.repository;

// ... other imports ...
import android.util.Log;

import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.EphemeralPrefs;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.data.local.models.RecordingData; // May not be needed directly if passing path/notes
import com.example.therapyai.data.remote.TherapyApiImpl;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.utils.AESUtil;
import com.example.therapyai.utils.HIPAAKeyManager;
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
    private final Gson gson; // Use Gson for easier JSON handling

    private RecordingRepository(TherapyApiImpl apiImpl) {
        this.ephemeralPrefs = EphemeralPrefs.getInstance();
        this.apiImpl = apiImpl;
        this.gson = new Gson(); // Initialize Gson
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

    // init and getInstance remain the same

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

            // Prepare Encrypted File Path
            encryptedFilePath = TherapyAIApp.getInstance().getCacheDir().getAbsolutePath() + "/enc_" + UUID.randomUUID().toString() + ".aes";
            encryptedFile = new File(encryptedFilePath);
            Log.d(TAG, "Encrypting to: " + encryptedFilePath);


            // Get Encryption Key
            SecretKey sessionKey = HIPAAKeyManager.getOrCreateKey(); // May prompt for auth if needed

            // Encrypt the File
            AESUtil.encryptFile(originalFile, encryptedFile, sessionKey);
            Log.d(TAG, "File encrypted successfully. Encrypted size: " + encryptedFile.length());

            if (!encryptedFile.exists() || encryptedFile.length() == 0) {
                throw new IOException("Encrypted file was not created or is empty.");
            }

            // Prepare Multipart Request Parts
            RequestBody requestFile = RequestBody.create(MediaType.parse("application/octet-stream"), encryptedFile);
            MultipartBody.Part filePart = MultipartBody.Part.createFormData("audio_file", encryptedFile.getName(), requestFile);

            String sessionId = UUID.randomUUID().toString(); // Generate unique session ID
            String metadataJson = prepareMetadata(noteCards, sessionId); // Pass noteCards list
            RequestBody metadataBody = RequestBody.create(MediaType.parse("application/json"), metadataJson);
            Log.d(TAG, "Metadata JSON: " + metadataJson);


            // 5. Get Auth Token
            String token = ephemeralPrefs.getSessionToken();
            if (token == null) {
                throw new IllegalStateException("User session token is missing. Cannot upload.");
            }
            String authTokenHeader = "Bearer " + token;


            // 6. Make API Call
            Log.d(TAG, "Initiating API call to upload session...");
            final File finalEncryptedFile = encryptedFile; // Need final variable for lambda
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
                            // Cleanup happens in finally block
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "Session upload failed for session ID: " + sessionId + " - Error: " + error);
                            logAuditEvent("SESSION_UPLOAD_FAILURE", "Session ID: " + sessionId + ", Error: " + error);
                            callback.onFailure("Upload failed: " + error);
                            // Cleanup happens in finally block
                        }
                    });

        } catch (Exception e) {
            Log.e(TAG, "Error during upload preparation or execution", e);
            callback.onFailure("Error preparing upload: " + e.getMessage());
            logAuditEvent("SESSION_UPLOAD_PREPARATION_ERROR", e.getMessage());
            // Cleanup happens in finally block even if exception occurs before API call

        } finally {
            // --- CRITICAL CLEANUP ---
            // Always attempt to delete both the original and encrypted files

            // Delete original raw file securely
            if (originalFile.exists()) {
                Log.d(TAG, "Cleaning up original file: " + originalFile.getAbsolutePath());
                AESUtil.secureDelete(originalFile);
                // originalFile.delete(); // Simple delete if secure is problematic
            } else {
                Log.w(TAG, "Original file cleanup skipped, file did not exist: " + originalFile.getAbsolutePath());
            }

            // Delete temporary encrypted file
            if (encryptedFile != null && encryptedFile.exists()) {
                Log.d(TAG, "Cleaning up encrypted file: " + encryptedFile.getAbsolutePath());
                // Encrypted file doesn't need secure delete, simple delete is fine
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


//package com.example.therapyai.data.repository;
//
//import android.content.Context;
//import android.util.Log;
//
//import com.example.therapyai.TherapyAIApp;
//import com.example.therapyai.data.local.EphemeralPrefs;
//import com.example.therapyai.data.local.models.NoteCard;
//import com.example.therapyai.data.local.models.RecordingData;
//import com.example.therapyai.data.remote.ApiServiceProvider;
//import com.example.therapyai.data.remote.TherapyApiImpl;
//import com.example.therapyai.data.remote.TherapyApiService;
//import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
//import com.example.therapyai.utils.AESUtil;
//import com.example.therapyai.utils.HIPAAKeyManager;
//
//import java.io.File;
//import java.io.IOException;
//import java.text.SimpleDateFormat;
//import java.util.Date;
//import java.util.List;
//import java.util.Locale;
//import java.util.UUID;
//
//import javax.crypto.SecretKey;
//
//import okhttp3.MediaType;
//import okhttp3.MultipartBody;
//import okhttp3.RequestBody;
//import retrofit2.Call;
//import retrofit2.Callback;
//import retrofit2.Response;
//
//public class RecordingRepository {
//    private static final String TAG = "RecordingRepository";
//
//    private static RecordingRepository instance;
//    private final TherapyApiImpl apiImpl;
//    private final EphemeralPrefs ephemeralPrefs;
//
//    public RecordingRepository(TherapyApiImpl apiImpl) {
//        this.ephemeralPrefs = EphemeralPrefs.getInstance();
//        this.apiImpl = apiImpl;
//    }
//
//    public static synchronized void init(boolean useMockData) {
//        if (instance == null) {
//            instance = new RecordingRepository(TherapyApiImpl.getInstance(useMockData));
//        }
//    }
//
//    public static synchronized RecordingRepository getInstance() {
//        if (instance == null) {
//            throw new IllegalStateException("RecordingRepository not initialized!");
//        }
//        return instance;
//    }
//
//
//
//    /**
//     * Interface for callbacks on recording submission
//     */
//    public interface RecordingSubmissionCallback {
//        void onSuccess(SessionSubmissionResponse response);
//        void onFailure(String errorMessage);
//    }
//
//    /**
//     * Uploads a recording session to the server with HIPAA-compliant encryption
//     *
//     * @param recordingData The recording data to upload
//     * @param noteCards     List of notes associated with the recording
//     * @param callback      Callback to report submission results
//     */
//    public void uploadRecordingSession(RecordingData recordingData,
//                                       List<NoteCard> noteCards,
//                                       RecordingSubmissionCallback callback) {
//        try {
//            File originalFile = new File(recordingData.getAudioFilePath());
//            if (!originalFile.exists()) {
//                callback.onFailure("Audio file not found");
//                return;
//            }
//
//            String encryptedFilePath = TherapyAIApp.getInstance().getCacheDir() + "/encrypted_" + System.currentTimeMillis() + ".aes";
//            File encryptedFile = new File(encryptedFilePath);
//
//            SecretKey sessionKey = HIPAAKeyManager.getOrCreateKey();
//
//            AESUtil.encryptFile(originalFile, encryptedFile, sessionKey);
//
//            RequestBody requestFile = RequestBody.create(MediaType.parse("application/octet-stream"), encryptedFile);
//
//            MultipartBody.Part filePart = MultipartBody.Part.createFormData("audio_file",
//                    encryptedFile.getName(), requestFile);
//
//            String sessionId = UUID.randomUUID().toString();
//
//            String metadata = prepareMetadata(recordingData, noteCards, sessionId);
//            RequestBody metadataBody = RequestBody.create(MediaType.parse("application/json"), metadata);
//
//            String authToken = "Bearer " + ephemeralPrefs.getSessionToken();
//
//            TherapyApiImpl.getInstance(false)
//                    .uploadSessionData(
//                            authToken,
//                            filePart,
//                            metadataBody,
//                            new TherapyApiImpl.ApiCallback<SessionSubmissionResponse>() {
//                @Override
//                public void onSuccess(SessionSubmissionResponse result) {
//                    // handle success and cleanup
//                }
//                @Override
//                public void onError(String error) {
//                    // handle error and cleanup
//                }
//            });
//
//        } catch (Exception e) {
//            Log.e(TAG, "Error uploading session", e);
//            callback.onFailure("Error preparing upload: " + e.getMessage());
//
//            // Log error for audit purposes
//            logAuditEvent("SESSION_UPLOAD_PREPARATION_ERROR", e.getMessage());
//        }
//    }
//
//    /**
//     * Creates a JSON string containing metadata about the recording session
//     */
//    private String prepareMetadata(RecordingData recordingData, List<NoteCard> noteCards, String sessionId) {
//        StringBuilder notesJson = new StringBuilder("[");
//        String summary = "";
//
//        // Process notes
//        for (int i = 0; i < noteCards.size(); i++) {
//            NoteCard card = noteCards.get(i);
//
//            if (card.getTitle().equals("Summary")) {
//                summary = card.getContent();
//                continue;
//            }
//
//            notesJson.append("{")
//                    .append("\"title\":\"").append(escape(card.getTitle())).append("\",")
//                    .append("\"timestamp\":\"").append(escape(card.getTimestamp())).append("\",")
//                    .append("\"content\":\"").append(escape(card.getContent())).append("\"")
//                    .append("}");
//
//            if (i < noteCards.size() - 1) {
//                notesJson.append(",");
//            }
//        }
//        notesJson.append("]");
//
//        // Format date
//        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
//        String currentDatetime = sdf.format(new Date());
//
//        // Build complete JSON
//        return "{"
//                + "\"session_id\":\"" + sessionId + "\","
//                + "\"user_id\":\"" + ephemeralPrefs.getUserId() + "\","
//                + "\"timestamp\":\"" + currentDatetime + "\","
//                + "\"file_encryption\":\"AES-GCM-256\","
//                + "\"summary\":\"" + escape(summary) + "\","
//                + "\"notes\":" + notesJson.toString()
//                + "}";
//    }
//
//    /**
//     * Basic string escaping for JSON
//     */
//    private String escape(String input) {
//        if (input == null) return "";
//        return input.replace("\\", "\\\\")
//                .replace("\"", "\\\"")
//                .replace("\n", "\\n")
//                .replace("\r", "\\r")
//                .replace("\t", "\\t");
//    }
//
//    /**
//     * Logs audit events for HIPAA compliance
//     */
//    private void logAuditEvent(String eventType, String details) {
//        // TODO: implement later logging to server
//        // apiService.logAuditEvent(authToken, eventType, details);
//
//        // For now, we'll just log locally
//        Log.i(TAG, "AUDIT: " + eventType + " - " + details);
//    }
//}
//
//
