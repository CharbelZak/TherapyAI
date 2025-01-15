package com.example.therapyai.data.remote;

// will handle sign in, sign up, etc.
import com.example.therapyai.data.local.models.User;

// This is a mock version. In real code, you'd implement Firebase or an HTTP API call.
public class AuthService {

    // Example: signIn, signUp, checkCredentials, etc.
    public User signIn(String email, String password) {
        // In real life:
        //   1) call FirebaseAuth.signInWithEmailAndPassword...
        //   2) On success, get user ID and build a User object
        // Here, mock it:
        if ("test@example.com".equals(email) && "123456".equals(password)) {
            return new User("fake_uid_123", email, "Test User", true);
        }
        return null; // sign-in failure or throw an exception
    }

    public User signUp(String email, String password, String displayName) {
        // Mock sign-up
        return new User("new_uid_456", email, displayName, false);
    }

    public boolean resetPassword(String email) {
        // Mock
        return true;
    }

    public boolean validateSavedCredentials(String uid, String token) {
        // For "remember me" check.
        // You might check if token is valid on the server side.
        // Mock:
        return "fake_uid_123".equals(uid);
    }
}

