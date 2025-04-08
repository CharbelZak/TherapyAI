package com.example.therapyai.data.remote;


import com.example.therapyai.data.remote.models.AudioDataResponse;
import com.example.therapyai.data.remote.models.DeviceRegistrationRequest;
import com.example.therapyai.data.remote.models.LoginRequest;
import com.example.therapyai.data.remote.models.LoginResponse;
import com.example.therapyai.data.remote.models.PasswordChangeRequest;
import com.example.therapyai.data.remote.models.PasswordResetResponse;
import com.example.therapyai.data.remote.models.ProcessedDataEntry;
import com.example.therapyai.data.remote.models.ProfileResponse;
import com.example.therapyai.data.remote.models.DataEntryResponse;
import com.example.therapyai.data.remote.models.RefreshTokenRequest;
import com.example.therapyai.data.remote.models.RefreshTokenResponse;
import com.example.therapyai.data.remote.models.SessionDetailResponse;
import com.example.therapyai.data.remote.models.SessionSubmissionResponse;
import com.example.therapyai.data.remote.models.SessionSummaryResponse;

import java.util.List;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface TherapyApiService {

    // --- Auth ---
    @POST("auth/login")
    Call<LoginResponse> login(@Body LoginRequest request);

    @POST("auth/forgot-password")
    Call<PasswordResetResponse> forgotPassword(@Query("email") String email);

    @POST("auth/change-password")
    Call<PasswordResetResponse> changePassword(
            @Header("Authorization") String token,
            @Body PasswordChangeRequest request
    );

    // Refresh endpoint
    @POST("auth/refresh")
    Call<RefreshTokenResponse> refreshToken(@Body RefreshTokenRequest request);

    @POST("devices/register")
    Call<Void> registerDevice(
            @Header("Authorization") String token,
            @Body DeviceRegistrationRequest request);

    @POST("devices/unregister/{userId}")
    Call<Void> unregisterDevice(
            @Header("Authorization") String token,
            @Path("userId") String userId);

    // --- Browse - profiles & sessions ---

    @GET("profiles/search")
    Call<List<ProfileResponse>> searchProfiles(
            @Header("Authorization") String token,
            @Query("query") String query);

    @GET("sessions/search") // Changed endpoint path for clarity
    Call<List<SessionSummaryResponse>> searchSessions(
            @Header("Authorization") String token,
            @Query("query") String query);

    @GET("sessions/{sessionId}/details")
    Call<SessionDetailResponse> getSessionDetails(
            @Header("Authorization") String token,
            @Path("sessionId") String sessionId
    );


    // --- Sessions - Upload ---

    @Multipart
    @POST("sessions/upload")
    Call<SessionSubmissionResponse> uploadSessionData(
            @Header("Authorization") String token,
            @Part MultipartBody.Part file,
            @Part("metadata") RequestBody metadata);


    @GET("data/processed/{dataId}")
    Call<ProcessedDataEntry> getProcessedDataDetails(
            @Header("Authorization") String token,
            @Path("dataId") String dataId);



    @GET("sessions/{sessionId}/audio")
    Call<AudioDataResponse> getSessionAudio(
            @Header("Authorization") String token,
            @Path("sessionId") String sessionId
    );


    // --- Inbox ---
    @GET("data/pending")
    Call<List<ProcessedDataEntry>> getPendingData(
            @Header("Authorization") String token);

    // --- Transcript Editing ---
    @GET("data/transcript/{dataId}") // Gets the (raw?) transcript JSON for editing
    Call<String> getSessionTranscriptForEditing( // Renamed for clarity
             @Header("Authorization") String token,
             @Path("dataId") String dataId);

    @PUT("data/transcript/{dataId}")
    Call<Void> submitFinalTranscript(
            @Header("Authorization") String token,
            @Path("dataId") String dataId,
            @Body String transcriptJson);
}
