package com.example.therapyai.data.remote;


import com.example.therapyai.data.remote.models.AudioDataResponse;
import com.example.therapyai.data.remote.models.FormSubmissionRequest;
import com.example.therapyai.data.remote.models.LoginRequest;
import com.example.therapyai.data.remote.models.LoginResponse;
import com.example.therapyai.data.remote.models.PasswordChangeRequest;
import com.example.therapyai.data.remote.models.PasswordResetResponse;
import com.example.therapyai.data.remote.models.ProcessedDataEntry;
import com.example.therapyai.data.remote.models.ProfileResponse;
import com.example.therapyai.data.remote.models.DataEntryResponse;
import com.example.therapyai.data.remote.models.RefreshTokenRequest;
import com.example.therapyai.data.remote.models.RefreshTokenResponse;

import java.util.List;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface TherapyApiService { // TODO: replace with real endpoints
    @POST("auth/login")
    Call<LoginResponse> login(@Body LoginRequest request);

    @POST("auth/forgot-password")
    Call<PasswordResetResponse> forgotPassword(@Query("email") String email);

    @GET("profiles/search")
    Call<List<ProfileResponse>> searchProfiles(
            @Header("Authorization") String token,
            @Query("query") String query);

    @GET("data/search")
    Call<List<DataEntryResponse>> searchDataEntries(
            @Header("Authorization") String token,
            @Query("query") String query);

    @GET("data/pending")
    Call<List<ProcessedDataEntry>> getPendingData(
            @Header("Authorization") String token);

    @GET("data/processed/{dataId}")
    Call<ProcessedDataEntry> getProcessedDataDetails(
            @Header("Authorization") String token,
            @Path("dataId") String dataId);

    @POST("data/processed/{dataId}/mark-viewed")
    Call<Void> markDataAsViewed(
            @Header("Authorization") String token,
            @Path("dataId") String dataId);


    @POST("auth/change-password")
    Call<PasswordResetResponse> changePassword(
            @Header("Authorization") String token,
            @Body PasswordChangeRequest request
    );

    @GET("sessions/{sessionId}/audio")
    Call<AudioDataResponse> getSessionAudio(
            @Header("Authorization") String token,
            @Path("sessionId") String sessionId
    );

    @POST("sessions/submit")
    Call<PasswordResetResponse> submitSessionData(
            @Header("Authorization") String token,
            @Body FormSubmissionRequest request
    );

    // Refresh endpoint
    @POST("auth/refresh")
    Call<RefreshTokenResponse> refreshToken(@Body RefreshTokenRequest request);

    @POST("devices/register")
    Call<Void> registerDevice(
            @Header("Authorization") String token,
            @Body DeviceRegistrationManager.DeviceRegistrationRequest request);
}
