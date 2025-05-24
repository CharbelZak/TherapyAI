package com.example.therapyai;

import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;

import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.util.AppStateTracker;

import org.jetbrains.annotations.Nullable;

public abstract class BaseSessionActivity extends AppCompatActivity {
    private static final String TAG = "BaseSessionActivity";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Set the activity to be secure - no screenshots or screen sharing
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );
    }    @Override
    protected void onResume() {
        super.onResume();
        // Pause the inactivity timer while this form is active
        Log.d(TAG, "onResume: Pausing session inactivity timer.");
        SessionManager.getInstance().pauseInactivityTimer();
        
        // Notify AppStateTracker that we're in a session activity
        AppStateTracker.getInstance().enterSessionState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Resume the inactivity timer when leaving this form
        Log.d(TAG, "onPause: Resuming session inactivity timer.");
        SessionManager.getInstance().resumeInactivityTimer();
        
        // Notify AppStateTracker that we're leaving the session activity
        AppStateTracker.getInstance().exitSessionState();
    }
}
