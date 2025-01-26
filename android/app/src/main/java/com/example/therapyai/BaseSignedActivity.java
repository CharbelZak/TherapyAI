package com.example.therapyai;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.ui.welcome.WelcomeActivity;

public abstract class BaseSignedActivity extends AppCompatActivity
        implements SessionManager.SessionTimeoutListener {

    private AlertDialog warningDialog;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // If session is not valid, redirect immediately
        if (!SessionManager.getInstance().isSessionValid()) {
            navigateToWelcome();
            return;
        }

        // We become the listener for session timeouts
        SessionManager.getInstance().setSessionTimeoutListener(this);
    }

    /**
     * Called when the user touches the screen or interacts in any way
     */
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        SessionManager.getInstance().updateLastActivityTime();
    }

    /**
     * Also update last activity time on any key events
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        SessionManager.getInstance().updateLastActivityTime();
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchTrackballEvent(MotionEvent event) {
        SessionManager.getInstance().updateLastActivityTime();
        return super.dispatchTrackballEvent(event);
    }

    /**
     * When the user returns to this Activity from background
     */
    @Override
    protected void onResume() {
        super.onResume();
        // Check if user was backgrounded too long ( > 15 min = force logout )
        SessionManager.getInstance().checkForegroundStatus();
        // If session is no longer valid, navigate away
        if (!SessionManager.getInstance().isSessionValid()) {
            navigateToWelcome();
        } else {
            // We are still valid, set ourselves as the timeout listener
            SessionManager.getInstance().setSessionTimeoutListener(this);
        }
    }

    /**
     * When the Activity goes into background
     */
    @Override
    protected void onPause() {
        super.onPause();
        dismissWarningDialog();
        // Mark time we went to background
        SessionManager.getInstance().setBackgroundTime();
    }

    /**
     * Implementation of SessionTimeoutListener:
     * Called by SessionManager at 14 minutes idle -> show a warning
     */
    @Override
    public void onSessionTimeoutWarning() {
        showWarningDialog();
    }

    /**
     * Show an AlertDialog warning the user that they will be logged out in 1 minute
     */
    private void showWarningDialog() {
        if (warningDialog != null && warningDialog.isShowing()) {
            return;
        }

        warningDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.session_timeout_title)
                .setMessage(R.string.session_timeout_message)
                .setPositiveButton(R.string.stay_logged_in, (dialog, which) -> {
                    // User wants to stay -> reset the activity time
                    SessionManager.getInstance().updateLastActivityTime();
                })
                .setCancelable(false)
                .show();
    }

    /**
     * Dismiss the warning dialog, if any
     */
    private void dismissWarningDialog() {
        if (warningDialog != null && warningDialog.isShowing()) {
            warningDialog.dismiss();
        }
        warningDialog = null;
    }

    /**
     * If the session is invalid, we jump to the welcome screen
     */
    private void navigateToWelcome() {
        Intent i = new Intent(this, WelcomeActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
