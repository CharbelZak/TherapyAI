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
        
        // DIAGNOSTIC: Log session activity lifecycle
        Log.d(TAG, "DIAGNOSTIC: BaseSessionActivity.onResume() - " + this.getClass().getSimpleName());
        Log.d(TAG, "DIAGNOSTIC: Task ID: " + getTaskId());
        Log.d(TAG, "DIAGNOSTIC: Current time: " + System.currentTimeMillis());
        
        // Pause the inactivity timer while this form is active
        Log.d(TAG, "onResume: Pausing session inactivity timer.");
        Log.d(TAG, "DIAGNOSTIC: Before pause - Session valid: " + SessionManager.getInstance().isSessionValid());
        Log.d(TAG, "DIAGNOSTIC: Before pause - Last activity time: " + SessionManager.getInstance().getLastActivityTime());
        SessionManager.getInstance().pauseInactivityTimer();
        
        // Notify AppStateTracker that we're in a session activity
        AppStateTracker.getInstance().enterSessionState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        
        // DIAGNOSTIC: Log session activity lifecycle
        Log.d(TAG, "DIAGNOSTIC: BaseSessionActivity.onPause() - " + this.getClass().getSimpleName());
        Log.d(TAG, "DIAGNOSTIC: Task ID: " + getTaskId());
        Log.d(TAG, "DIAGNOSTIC: Current time: " + System.currentTimeMillis());
        Log.d(TAG, "DIAGNOSTIC: Is finishing: " + isFinishing());
        
        // Resume the inactivity timer when leaving this form
        Log.d(TAG, "onPause: Resuming session inactivity timer.");
        Log.d(TAG, "DIAGNOSTIC: Before resume - Session valid: " + SessionManager.getInstance().isSessionValid());
        Log.d(TAG, "DIAGNOSTIC: Before resume - Last activity time: " + SessionManager.getInstance().getLastActivityTime());
        SessionManager.getInstance().resumeInactivityTimer();
        Log.d(TAG, "DIAGNOSTIC: After resume - Last activity time: " + SessionManager.getInstance().getLastActivityTime());
        
        // Notify AppStateTracker that we're leaving the session activity
        AppStateTracker.getInstance().exitSessionState();
    }
}
