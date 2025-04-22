package com.example.therapyai;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.Toast;

import org.jetbrains.annotations.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.ui.welcome.WelcomeActivity;

public abstract class BaseSignedActivity extends AppCompatActivity
        implements SessionManager.SessionTimeoutListener,
        SessionManager.ReAuthListener  {

    private static final int REQUEST_CODE_REAUTH = 1001;
    private AlertDialog warningDialog;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Set the activity to be secure - no screenshots or screen sharing
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );


        // If session is not valid, redirect immediately
        if (!SessionManager.getInstance().isSessionValid()) {
            Log.d("BaseSignedActivity", "Session is not valid, navigating to WelcomeActivity");
            navigateToWelcome();
            return;
        }

        // become the listener for session timeouts
        SessionManager.getInstance().setSessionTimeoutListener(this);

        // become the listener for re-authentication
        SessionManager.getInstance().setReAuthListener(this);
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
     * This is called whenever a piece of code in the app
     * hits UserNotAuthenticatedException and calls requestReauthentication().
     * Show a device credential or BiometricPrompt without killing the Activity.
     * */
    @Override
    public void onReAuthRequested() {
        runOnUiThread(() -> {
            showReAuthPrompt();
        });
    }


    private void showReAuthPrompt() {
        KeyguardManager keyguardManager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (keyguardManager != null && keyguardManager.isKeyguardSecure()) {
            Intent authIntent = keyguardManager.createConfirmDeviceCredentialIntent(
                    "Re-authentication required",
                    "Please unlock to continue"
            );
            startActivityForResult(authIntent, REQUEST_CODE_REAUTH);
        } else {
            SessionManager.getInstance().forceLogout();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_REAUTH) {
            if (resultCode == RESULT_OK) {
                // User re-authenticated successfully
                Log.d("BaseSignedActivity", "User re-authenticated successfully. Key should be unlocked now.");
                //TODO: maybe implement a retry of last action with something like a callback
                //      where we call the last action that failed due to UserNotAuthenticatedException
                //      might be an over kill. idk.

                // we will use toast to alert the user to try last action again.
                Toast.makeText(this, "Re-Authed, Try last action again", Toast.LENGTH_SHORT).show();

            } else {
                // User canceled or failed
                SessionManager.getInstance().forceLogout();
            }
        }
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
