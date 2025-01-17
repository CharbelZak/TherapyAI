package com.example.therapyai;

import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.ui.welcome.WelcomeActivity;

public abstract class BaseSignedActivity extends AppCompatActivity {

    private long backgroundThresholdMs = 5 * 60 * 1000; // 5 minutes

    @Override
    protected void onStop() {
        super.onStop();
        // mark time when stops? and then check when resumes?
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (!SessionManager.getInstance().isSessionValid()) {
            // Session expired or invalid
            goToWelcomeActivity();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // check if recreated and not fully destroyed
        if (isFinishing()) {
            SessionManager.getInstance().logout();
        }

    }

    private void goToWelcomeActivity() {
        Intent intent = new Intent(this, WelcomeActivity.class);
        // Clear the back stack
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish(); // end current activity
    }
}

