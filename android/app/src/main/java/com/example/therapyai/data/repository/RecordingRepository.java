package com.example.therapyai.data.repository;

import android.security.keystore.UserNotAuthenticatedException;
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
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.AEADBadTagException;
import javax.crypto.CipherInputStream;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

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

    public void uploadRecordingSession(String encryptedAudioFilePath,
                                       String encryptedDekBase64, // New parameter
                                       String patientInfo,
                                       String therapistInfo,
                                       List<NoteCard> noteCards,
                                       RecordingSubmissionCallback callback) {

        File encryptedAudioFile = new File(encryptedAudioFilePath);
        SecretKey sessionDEK = null; // To hold the plaintext DEK for this operation

        try {

            if (!encryptedAudioFile.exists() || encryptedAudioFile.length() <= AESUtil.GCM_IV_LENGTH) {
                Log.e(TAG, "Encrypted audio file is missing or too small: " + encryptedAudioFilePath);
                callback.onFailure("Encrypted audio file not found or is invalid.");
                logAuditEvent("SESSION_UPLOAD_ERROR_PRE_UPLOAD", "Encrypted file missing/invalid: " + encryptedAudioFilePath);
                return;
            }
            if (encryptedDekBase64 == null || encryptedDekBase64.isEmpty()) {
                Log.e(TAG, "Encrypted Data Encryption Key (DEK) is missing.");
                callback.onFailure("Session encryption key is missing.");
                logAuditEvent("SESSION_UPLOAD_ERROR_PRE_UPLOAD", "Encrypted DEK missing.");
                return;
            }

            Log.d(TAG, "Audio file for upload. Path: " + encryptedAudioFile.getAbsolutePath() + ", Size: " + encryptedAudioFile.length());
            Log.d(TAG, "Attempting to decrypt DEK for audio streaming.");

            SecretKey kek = HIPAAKeyManager.getOrCreateKey(); // This might throw UserNotAuthenticatedException

            byte[] encryptedDekBytes = Base64.decode(encryptedDekBase64, Base64.NO_WRAP);
            byte[] sessionDEKBytes = AESUtil.decryptAesGcm(encryptedDekBytes, kek);
            sessionDEK = new SecretKeySpec(sessionDEKBytes, 0, sessionDEKBytes.length, "AES");
            Arrays.fill(sessionDEKBytes, (byte) 0); // Clear sensitive bytes from intermediate array
            Arrays.fill(encryptedDekBytes, (byte) 0); // Clear sensitive bytes from intermediate array

            Log.d(TAG, "DEK decrypted successfully. Proceeding with audio stream decryption.");

            // --- Final reference for lambda ---
            final SecretKey finalSessionDEK = sessionDEK;

            RequestBody requestFile = new RequestBody() {
                @Nullable
                @Override
                public MediaType contentType() {
                    return MediaType.parse("application/octet-stream");
                }

                @Override
                public long contentLength() {
                    return -1;
                }                @Override
                public void writeTo(@NonNull okio.BufferedSink sink) throws IOException {
                    if (!encryptedAudioFile.exists()) {
                        Log.e(TAG, "FATAL: Encrypted audio file disappeared before writeTo: " + encryptedAudioFile.getAbsolutePath());
                        throw new IOException("Source audio file disappeared: " + encryptedAudioFile.getName());
                    }
                    
                    try (FileInputStream fis = new FileInputStream(encryptedAudioFile)) {
                        // Check file size and verify it's large enough to contain at least an IV
                        long fileSize = encryptedAudioFile.length();
                        if (fileSize <= AESUtil.GCM_IV_LENGTH) {
                            throw new IOException("Encrypted file too small to contain IV + data: " + fileSize + " bytes");
                        }
                        
                        // Log the first few bytes of the file for diagnostic purposes
                        byte[] headerBytes = new byte[Math.min(32, (int)fileSize)];
                        int bytesRead = fis.read(headerBytes);
                        Log.d(TAG, "File header (" + bytesRead + " bytes): " + Base64.encodeToString(headerBytes, Base64.NO_WRAP));
                        
                        // Reset the stream to the beginning
                        fis.close();
                        
                        // Now attempt to decrypt with a new stream
                        FileInputStream newFis = new FileInputStream(encryptedAudioFile);
                        try (CipherInputStream cis = AESUtil.createDecryptingInputStream(newFis, finalSessionDEK)) {
                            byte[] buffer = new byte[8192];
                            int read;
                            while ((read = cis.read(buffer)) != -1) {
                                sink.write(buffer, 0, read);
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error during streaming audio decryption for upload", e);
                            throw new IOException("Audio decryption stream failed: " + e.getMessage(), e);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error opening or reading encrypted audio file", e);
                        throw new IOException("Error accessing encrypted audio file: " + e.getMessage(), e);
                    }
                }
            };

            String originalFileName = "session_audio_" + UUID.randomUUID().toString() + ".m4a";
            MultipartBody.Part filePart = MultipartBody.Part.createFormData("audio_file", originalFileName, requestFile);

            String metadataJson = prepareMetadata(noteCards, patientInfo, therapistInfo);
            RequestBody metadataBody = RequestBody.create(MediaType.parse("application/json"), metadataJson);

            String token = ephemeralPrefs.getSessionToken();
            if (token == null) {
                callback.onFailure("User session token is missing.");
                logAuditEvent("SESSION_UPLOAD_ERROR_AUTH", "Missing session token.");
                return;
            }
            String authTokenHeader = "Bearer " + token;

            apiImpl.uploadSessionData(
                    authTokenHeader,
                    filePart,
                    metadataBody,
                    new TherapyApiImpl.ApiCallback<SessionSubmissionResponse>() {
                        @Override
                        public void onSuccess(SessionSubmissionResponse result) {
                            Log.i(TAG, "Session upload (DEK decrypted stream) successful for session ID: " + result.getSessionId());
                            logAuditEvent("SESSION_UPLOAD_SUCCESS", "session ID: " + result.getSessionId() + " (DEK decrypted)");
                            callback.onSuccess(result);
                            cleanupEncryptedFile(encryptedAudioFile);
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "Session upload (DEK decrypted stream) failed - Error: " + error);
                            logAuditEvent("SESSION_UPLOAD_FAILURE", "Error: " + error + " (DEK decrypted stream)");
                            callback.onFailure("Upload failed: " + error);
                            cleanupEncryptedFile(encryptedAudioFile);
                        }
                    });

        } catch (UserNotAuthenticatedException unae) {
            Log.e(TAG, "Keystore key authentication required to decrypt DEK.", unae);
            callback.onFailure("Key authentication required: " + unae.getMessage()); // This message will be checked by SessionHostActivity
            logAuditEvent("SESSION_UPLOAD_ERROR_KEK_AUTH", unae.getMessage());
            // DO NOT delete the audio file here; user needs to re-authenticate to decrypt DEK and retry.
        } catch (AEADBadTagException ae) { // Catching this specifically if DEK decryption fails
            Log.e(TAG, "AEADBadTagException while decrypting DEK. Likely KEK auth issue or corrupted DEK.", ae);
            callback.onFailure("Key authentication required or session key corrupt: " + ae.getMessage());
            logAuditEvent("SESSION_UPLOAD_ERROR_DEK_DECRYPT_FAIL", ae.getMessage());
        }
        catch (Exception e) {
            Log.e(TAG, "Error during upload preparation (DEK or audio stream)", e);
            callback.onFailure("Error preparing upload: " + e.getMessage());
            logAuditEvent("SESSION_UPLOAD_PREPARATION_ERROR", e.getMessage() + " (DEK stream)");
            // If we failed before API call and it's not an auth issue, audio file might still be there.
            // The callbacks won't be called, so no cleanupEncryptedFile. This might be okay for a retry.
        } finally {
            if (sessionDEK != null) {
                sessionDEK = null;
                Log.d(TAG, "Plaintext sessionDEK cleared from memory in repository.");
            }
        }
    }

    private void cleanupEncryptedFile(File fileToClean) {
        if (fileToClean != null && fileToClean.exists()) {
            Log.d(TAG, "Cleaning up ENCRYPTED source file: " + fileToClean.getAbsolutePath());
            AESUtil.secureDelete(fileToClean);
            Log.d(TAG, "File cleanup finished for: " + fileToClean.getName());
        } else if (fileToClean != null) {
            Log.w(TAG, "Encrypted source file for cleanup not found (already deleted or never existed): " + fileToClean.getAbsolutePath());
        } else {
            Log.w(TAG, "Encrypted source file for cleanup was null.");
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


    private void logAuditEvent(String eventType, String details) {
        String userId = ephemeralPrefs.getUserId();
        Log.i("AUDIT_EVENT", eventType + " - User: " + (userId != null ? userId : "UNKNOWN") + " - Details: " + details);
    }
}