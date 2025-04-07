package com.example.therapyai.data.local;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.therapyai.data.repository.NotificationRepository;
import com.example.therapyai.ui.welcome.WelcomeActivity;

/**
 * SessionManager handles user session state, timeouts, and forced logout.
 *
 * - Inactivity Timeout: 14 minutes -> show warning
 * - Absolute Timeout: 15 minutes -> force logout
 */
public class SessionManager {
    private static final String TAG = "SessionManager";
    private Runnable delayedLogoutRunnable; // Add this line


    // Time thresholds
    private static final long INACTIVITY_TIMEOUT = 14 * 60 * 1000; // 14 minutes
    private static final long ABSOLUTE_TIMEOUT   = 15 * 60 * 1000; // 15 minutes

    private static SessionManager instance;

    private final Context appContext;
    private final Handler handler;
    private Runnable inactivityRunnable;

    private long lastActivityTime;
    private long backgroundTime;

    private ReAuthListener reauthListener;
    private SessionTimeoutListener timeoutListener;

    public enum UserType { PATIENT, THERAPIST }

    /**
     * For the Activity/Fragment to receive a "time to warn user" event.
     */
    public interface SessionTimeoutListener {
        void onSessionTimeoutWarning(); // show a warning dialog or some UI
    }

    public interface ReAuthListener {
        void onReAuthRequested();
    }

    public void setReAuthListener(ReAuthListener listener) {
        this.reauthListener = listener;
    }

    public void requestReAuthentication() {
        if (reauthListener != null) {
            reauthListener.onReAuthRequested();
        }
    }


    private SessionManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.handler = new Handler(Looper.getMainLooper());
    }

    public static synchronized void init(Context context) {
        if (instance == null) {
            instance = new SessionManager(context);
        }
    }

    public static synchronized SessionManager getInstance() {
        if (instance == null) {
            throw new IllegalStateException("SessionManager not initialized!");
        }
        return instance;
    }

    /**
     * Called whenever the user interacts with the app (key press, touch, etc.).
     * Resets the inactivity timer.
     */
    public void updateLastActivityTime() {
        lastActivityTime = System.currentTimeMillis();
        cancelDelayedLogout(); // Cancel pending delayed logout
        resetInactivityTimer();
    }

    /**
     * Check if the session is valid:
     * - 1) The user data is still present in EphemeralPrefs
     * - 2) The user hasn't exceeded the absolute timeout (15min)
     */
    public boolean isSessionValid() {
        // If userType or userId in ephemeral is null => not logged in
        if (getUserType() == null || getUserId() == null) {
            return false;
        }
        long inactiveDuration = System.currentTimeMillis() - lastActivityTime;
        return (inactiveDuration <= ABSOLUTE_TIMEOUT);
    }

    /**
     * Inactivity Timer:
     * After 14 minutes of inactivity, we post a warning via the listener.
     * We then schedule a forced logout in 1 minute if user does nothing.
     */
    private void resetInactivityTimer() {
        handler.removeCallbacks(inactivityRunnable);
        inactivityRunnable = () -> {
            long inactiveDuration = System.currentTimeMillis() - lastActivityTime;
            if (inactiveDuration >= INACTIVITY_TIMEOUT) {
                Log.d(TAG, "Inactivity threshold reached. Warning user...");
                notifyTimeoutWarning();
            }
        };
        // Post the check 14 minutes from now
        handler.postDelayed(inactivityRunnable, INACTIVITY_TIMEOUT);
    }

    /**
     * Called when user has been idle for 14 minutes.
     * We warn them, and schedule a forced logout in 1 minute.
     */
    private void notifyTimeoutWarning() {
        if (timeoutListener != null) {
            timeoutListener.onSessionTimeoutWarning();
        }
        // Cancel any existing delayed logout
        cancelDelayedLogout();
        delayedLogoutRunnable = this::delayedLogout;
        handler.postDelayed(delayedLogoutRunnable, 65_000); // Updated line
    }

    public void cancelDelayedLogout() { // Add this method
        if (delayedLogoutRunnable != null) {
            handler.removeCallbacks(delayedLogoutRunnable);
            delayedLogoutRunnable = null;
        }
    }

    /**
     * Called from onPause() in the activity to record background time and
     * cancel the inactivity check while in background.
     */
    public void setBackgroundTime() {
        backgroundTime = System.currentTimeMillis();
        handler.removeCallbacks(inactivityRunnable);
    }

    /**
     * Called from onResume() in the activity:
     * If the app was in background > 15 minutes => immediate logout
     * Otherwise, reset inactivity time (user has returned)
     */
    public void checkForegroundStatus() {
        long backgroundDuration = System.currentTimeMillis() - backgroundTime;
        if (backgroundDuration > ABSOLUTE_TIMEOUT) {
            // Exceeded absolute timeout in background
            Log.d(TAG, "App in background > 15 minutes. Forcing logout...");
            forceLogout();
        } else {
            // User is back. Consider them active right now.
            updateLastActivityTime();
        }
    }

    /**
     * Clears ephemeral data and navigates to the welcome screen.
     */
    public void forceLogout() {
        // Clean ephemeral data
        EphemeralPrefs.getInstance().clearAll();
        // Cancel any queued warnings
        handler.removeCallbacks(inactivityRunnable);

        // Navigate to login/welcome
        Intent intent = new Intent(appContext, WelcomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        appContext.startActivity(intent);
    }

    /**
     * Public method to manually logout user (e.g. from a logout button).
     */
    public void logout() {
        NotificationRepository.getInstance().unregisterDevice();
        forceLogout();
    }

    /**
     * For the activity to listen for inactivity warnings.
     */
    public void setSessionTimeoutListener(SessionTimeoutListener listener) {
        this.timeoutListener = listener;
    }

    // -------------------------
    //  Ephemeral-based user data
    // -------------------------
    public void setUserType(UserType userType) {
        if (userType == null) {
            EphemeralPrefs.getInstance().storeUserType(null);
        } else {
            EphemeralPrefs.getInstance().storeUserType(userType.name());
        }
    }

    public UserType getUserType() {
        String stored = EphemeralPrefs.getInstance().getUserType();
        if (stored == null) return null;
        try {
            return UserType.valueOf(stored.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setUserId(String userId) {
        EphemeralPrefs.getInstance().storeUserId(userId);
    }

    public String getUserId() {
        return EphemeralPrefs.getInstance().getUserId();
    }

    public void delayedLogout(){
        if (System.currentTimeMillis() - lastActivityTime >= INACTIVITY_TIMEOUT) {
            forceLogout();
        }
    }

    public void setLoginUser(String email,
                             String id,
                             String dateOfBirth,
                             String password,
                             UserType userType) {
        EphemeralPrefs ephemeralPrefs = EphemeralPrefs.getInstance();
        ephemeralPrefs.storeUserEmail(email);
        ephemeralPrefs.storeUserId(id);
        ephemeralPrefs.storeUserPassword(password);
        ephemeralPrefs.storeUserType(userType.name());
        ephemeralPrefs.storeUserDateOfBirth(dateOfBirth);

        updateLastActivityTime();
        setBackgroundTime();

        NotificationRepository.getInstance().registerDevice();
    }

    public String getUserEmail() {
        return EphemeralPrefs.getInstance().getUserEmail();
    }
    public String getUserDateOfBirth() {
        return EphemeralPrefs.getInstance().getUserDateOfBirth();
    }
}
