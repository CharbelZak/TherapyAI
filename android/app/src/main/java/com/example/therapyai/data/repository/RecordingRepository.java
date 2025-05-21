package com.example.therapyai.data.repository;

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
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.CipherInputStream;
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
     * Uploads an already encrypted recording session to the server.
     *
     * @param encryptedAudioFilePath Path to the already encrypted audio file.
     * @param patientInfo           Patient information (e.g., name, ID).
     * @param therapistInfo         Therapist information (e.g., name, ID).
     * @param noteCards             List of note cards associated with the session.
     * @param callback              Callback for success or failure.
     */
    public void uploadRecordingSession(String encryptedAudioFilePath, // Path to the ALREADY ENCRYPTED file
                                       String patientInfo,
                                       String therapistInfo,
                                       List<NoteCard> noteCards,
                                       RecordingSubmissionCallback callback) {

        File encryptedFile = new File(encryptedAudioFilePath);

        try {
            if (!encryptedFile.exists() || encryptedFile.length() <= AESUtil.GCM_IV_LENGTH) {
                Log.e(TAG, "Encrypted audio file is missing or too small: " + encryptedAudioFilePath);
                callback.onFailure("Encrypted audio file not found or is invalid.");
                logAuditEvent("SESSION_UPLOAD_ERROR_PRE_UPLOAD", "Encrypted file missing/invalid: " + encryptedAudioFilePath);
                return;
            }
            Log.d(TAG, "Encrypted file for upload. Path: " + encryptedFile.getAbsolutePath() + ", Size: " + encryptedFile.length());

            final SecretKey sessionKey = HIPAAKeyManager.getOrCreateKey(); // For decryption

            RequestBody requestFile = new RequestBody() {
                @Nullable
                @Override
                public MediaType contentType() {
                    return MediaType.parse("application/octet-stream"); // Type of the DECRYPTED data
                }

                @Override
                public long contentLength() {
                    // Ai bot suggestion below if we cant send chunks:
                    // Returning -1 enables chunked transfer if the server supports it.
                    // To get the exact decrypted length, you'd have to either:
                    // 1. Decrypt to a temp file first (less ideal for streaming).
                    // 2. Read the original file size before encryption and store it.
                    // 3. Perform a "dry run" decryption to count bytes.
                    // For AES/GCM, decrypted_size = encrypted_size - IV_length - GCM_tag_length (if tag is part of file, not common for stream)
                    // Since our IV is prepended, and GCM tag is handled by Cipher, it's tricky.
                    // Best to return -1 or decrypt to temp file if server requires Content-Length.
                    return -1;
                }

                @Override
                public void writeTo(@NonNull okio.BufferedSink sink) throws IOException {
                    try (FileInputStream fis = new FileInputStream(encryptedFile);
                         CipherInputStream cis = AESUtil.createDecryptingInputStream(fis, sessionKey)) {

                        byte[] buffer = new byte[8192]; // Larger buffer for I/O
                        int read;
                        while ((read = cis.read(buffer)) != -1) {
                            sink.write(buffer, 0, read);
                        }
                        // sink.flush(); // Not typically needed here, Retrofit/OkHttp handles it.
                    } catch (Exception e) { // Catch crypto and IO exceptions during streaming
                        Log.e(TAG, "Error during streaming decryption for upload", e);
                        throw new IOException("Decryption stream failed: " + e.getMessage(), e);
                    }
                }
            };

            String originalFileName = "session_audio_" + UUID.randomUUID().toString() + ".m4a"; // Or more meaningful name
            MultipartBody.Part filePart = MultipartBody.Part.createFormData("audio_file", originalFileName, requestFile);

            String metadataJson = prepareMetadata(noteCards, patientInfo, therapistInfo);
            RequestBody metadataBody = RequestBody.create(MediaType.parse("application/json"), metadataJson);

            String token = ephemeralPrefs.getSessionToken();
            if (token == null) {
                callback.onFailure("User session token is missing.");
                logAuditEvent("SESSION_UPLOAD_ERROR_AUTH", "Missing session token.");
                return; // Return early
            }
            String authTokenHeader = "Bearer " + token;

            Log.d(TAG, "Initiating API call to upload DECRYPTED session data (via streaming)...");
            apiImpl.uploadSessionData(
                    authTokenHeader,
                    filePart,
                    metadataBody,
                    new TherapyApiImpl.ApiCallback<SessionSubmissionResponse>() {
                        @Override
                        public void onSuccess(SessionSubmissionResponse result) {
                            Log.i(TAG, "Session upload (decrypted stream) successful for session ID: " + result.getSessionId());
                            logAuditEvent("SESSION_UPLOAD_SUCCESS", "session ID: " + result.getSessionId() + " (decrypted)");
                            callback.onSuccess(result);
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "Session upload (decrypted stream) failed - Therapist: " + therapistInfo + " - Error: " + error);
                            logAuditEvent("SESSION_UPLOAD_FAILURE", "Therapist: " + therapistInfo + ", Error: " + error + " (decrypted stream)");
                            callback.onFailure("Upload failed: " + error);
                        }
                    });

        } catch (SecurityException se) { // Catch key auth issues specifically
            Log.e(TAG, "SecurityException during upload prep (likely user auth for key decryption)", se);
            callback.onFailure("Key authentication required: " + se.getMessage()); // Pass specific message
            logAuditEvent("SESSION_UPLOAD_ERROR_KEY_AUTH", se.getMessage());
        } catch (Exception e) {
            Log.e(TAG, "Error during upload preparation or execution (decrypted stream)", e);
            callback.onFailure("Error preparing upload: " + e.getMessage());
            logAuditEvent("SESSION_UPLOAD_PREPARATION_ERROR", e.getMessage() + " (decrypted stream)");
        } finally {
            // Securely delete the encrypted source file from the device after the upload attempt
            if (encryptedFile != null && encryptedFile.exists()) {
                Log.d(TAG, "Cleaning up ENCRYPTED source file after upload attempt: " + encryptedFile.getAbsolutePath());
                AESUtil.secureDelete(encryptedFile);
            } else if (encryptedAudioFilePath != null) { // Log if path was provided but file not found
                Log.w(TAG, "Encrypted source file for cleanup not found (already deleted or never existed): " + encryptedAudioFilePath);
            }
            Log.d(TAG,"File cleanup finished for upload process.");
        }
    }

    /**
     * Creates a JSON string containing metadata using Gson.
     */
    private String prepareMetadata(List<NoteCard> noteCards, String patientData, String therapistData) {
        JsonObject metadata = new JsonObject();
        JsonArray generalNotesArray = new JsonArray();
        JsonArray timedNotesArray = new JsonArray();
        String summaryContent = "";

        // Separate notes and summary
        for (NoteCard card : noteCards) {
            if ("Summary".equals(card.getTitle())) {
                summaryContent = card.getContent() != null ? card.getContent() : "";
            }
            else if (card.getTimestamp() != null && !card.getTimestamp().isEmpty()) {
                JsonObject noteObject = new JsonObject();
                noteObject.addProperty("timestamp", card.getTimestamp());
                noteObject.addProperty("content", card.getContent());
                timedNotesArray.add(noteObject);

            }else {
                JsonObject noteObject = new JsonObject();
                noteObject.addProperty("content", card.getContent());
                generalNotesArray.add(noteObject);
            }
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy", Locale.US);
        String currentDatetime = sdf.format(new Date());

        metadata.addProperty("therapist", therapistData);
        metadata.addProperty("patient", patientData);
        metadata.addProperty("session_date", currentDatetime);
        metadata.addProperty("summary", summaryContent);
        metadata.add("generalNotes", generalNotesArray);
        metadata.add("timedNotes", timedNotesArray);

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
