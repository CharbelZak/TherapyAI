package com.example.therapyai.data.repository;


import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.remote.TherapyApiImpl;
import com.example.therapyai.data.remote.models.LoginResponse;
import com.example.therapyai.data.remote.models.PasswordResetResponse;

/**
 * A repository that orchestrates authentication-related API calls
 * and optionally handles storing tokens, etc.
 */
public class AuthRepository {

    private static AuthRepository instance;
    private final TherapyApiImpl apiImpl;

    // Private constructor
    private AuthRepository(TherapyApiImpl apiImpl) {
        this.apiImpl = apiImpl;
    }

    /**
     * Get a singleton instance of AuthRepository.
     * @param useMockData whether to use mock data or real network calls
     */
    public static synchronized void init(boolean useMockData) {
        if (instance == null) {
            instance = new AuthRepository(TherapyApiImpl.getInstance(useMockData));
        }
    }

    public static synchronized AuthRepository getInstance() {
        if (instance == null) {
            throw new IllegalStateException("AuthRepository not initialized!");
        }
        return instance;
    }

    // --------------------------------------------
    // Callback interfaces for the UI layer
    // --------------------------------------------
    public interface LoginCallback {
        void onSuccess(boolean success);
        void onError(String error);
    }

    public interface PasswordResetCallback {
        void onSuccess(PasswordResetResponse response);
        void onError(String error);
    }

    // --------------------------------------------
    // PUBLIC METHODS (the API to the rest of the app)
    // --------------------------------------------

    /**
     * Logs in a user with username/password.
     */
    public void login(String email, String password, LoginCallback callback) {
        // Maybe do validation here or token checks
        apiImpl.loginUser(email, password, new TherapyApiImpl.ApiCallback<LoginResponse>() {
            @Override
            public void onSuccess(LoginResponse result) {
                // store tokens maybe
                // Then notify callback
                loginToSessionManager(result, email);
                callback.onSuccess(true);
            }

            @Override
            public void onError(String error) {
                callback.onError(error);
            }
        });
    }

    private void loginToSessionManager(LoginResponse result, String email) {
        String userType = result.getUserType().toLowerCase();
        switch (userType) {
            case "patient":
                SessionManager.getInstance().setUserType(SessionManager.UserType.PATIENT);
                break;
            case "therapist":
                SessionManager.getInstance().setUserType(SessionManager.UserType.THERAPIST);
                break;
            default:
                break;
        }
        SessionManager.getInstance().setUserId(result.getUserId());
        SessionManager.getInstance().setUserEmail(email);
        // Maybe store token in session manager
    }

    /**
     * For "forgot password" or "reset password" flows.
     */
    public void forgotPassword(String email, PasswordResetCallback callback) {
        apiImpl.forgotPassword(email, new TherapyApiImpl.ApiCallback<PasswordResetResponse>() {
            @Override
            public void onSuccess(PasswordResetResponse result) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(String error) {
                callback.onError(error);
            }
        });
    }

    /**
     * Changes the password using a token from the user,
     * plus a secondary token or code, and the new password itself.
     */
    public void changePassword(String token, String securityToken, String newPassword, PasswordResetCallback callback) {
        apiImpl.changePassword(token, securityToken, newPassword, new TherapyApiImpl.ApiCallback<PasswordResetResponse>() {
            @Override
            public void onSuccess(PasswordResetResponse result) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(String error) {
                callback.onError(error);
            }
        });
    }



    // maybe store token or user info in session manager

}
