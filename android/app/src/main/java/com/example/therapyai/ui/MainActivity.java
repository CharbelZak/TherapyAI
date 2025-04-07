package com.example.therapyai.ui;

import androidx.appcompat.widget.Toolbar;
import androidx.core.app.NotificationCompat;
import androidx.fragment.app.Fragment;

import android.annotation.SuppressLint;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import android.widget.Toast;


import com.example.therapyai.BaseSignedActivity;
import com.example.therapyai.R;


import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.repository.ProcessedDataRepository;
import com.example.therapyai.ui.browse.InboxActivity;
import com.example.therapyai.ui.fragments.patient.PatientSearchFragment;
import com.example.therapyai.ui.fragments.patient.PatientSessionFragment;
import com.example.therapyai.ui.fragments.therapist.TherapistSessionFragment;
import com.example.therapyai.ui.fragments.therapist.TherapistSearchFragment;

import com.example.therapyai.ui.welcome.WelcomeActivity;
import com.example.therapyai.utils.NotificationHelper;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;


import com.example.therapyai.ui.fragments.BrowseFragment;

public class MainActivity extends BaseSignedActivity {

    private SessionManager.UserType currentType;
    private BottomNavigationView bottomNavigation;
    private BadgeDrawable inboxBadge;

    @SuppressLint("NonConstantResourceId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d("MainActivity", "onCreate");

        // block screen shots
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );

        setContentView(R.layout.activity_main);

        //TODO remove this when done testing
        FloatingActionButton  testNotificationButton = findViewById(R.id.test_notification); // Add a button to your layout
        if (testNotificationButton != null) {
            testNotificationButton.setOnClickListener(v -> {
                // Test the default notification
                // sendTestNotification("Simple Test", "Goes to MainActivity.");

                // Test the deep-link notification using the overloaded helper
                sendDeepLinkNotificationHelper(
                        "Transcript Ready",
                        "Tap to review in your Inbox.",
                        "mock_transcript_id_003" // Example ID
                );
            });
        }


        currentType = SessionManager.getInstance().getUserType();
        if (currentType == null) {
            Log.d("UserType", "Use Type is null, logging out");
            SessionManager.getInstance().forceLogout();
            Intent intent = new Intent(this, WelcomeActivity.class);
            startActivity(intent);
            finish();
            return;
        }

        // log with logcat usertype
        Log.d("UserType", "Use Type: " + currentType);

        bottomNavigation = findViewById(R.id.bottomNavigation);
        Toolbar toolbar = findViewById(R.id.mainToolbar);
        setSupportActionBar(toolbar);

        // Set up the inbox badge
        inboxBadge = bottomNavigation.getOrCreateBadge(R.id.nav_browse);
        inboxBadge.setBackgroundColor(getResources().getColor(R.color.Plum));
        inboxBadge.setVisible(false);

        // Observe pending data count for the badge
        ProcessedDataRepository.getInstance().getPendingCount().observe(this, count -> {
            if (count > 0) {
                inboxBadge.setVisible(true);
                inboxBadge.setNumber(count);
            } else {
                inboxBadge.setVisible(false);
            }
        });

        // If no previous state, open default tab
        if (savedInstanceState == null) {
            bottomNavigation.setSelectedItemId(R.id.nav_session);
            getSupportActionBar().setTitle("Session");
            loadSessionFragment();
        }

        bottomNavigation.setOnItemSelectedListener(item -> { // cant switch case because R.id.nav_session is not a constant
            if (item.getItemId() == R.id.nav_session){
                getSupportActionBar().setTitle("Session");
                loadSessionFragment();
                return true;
            } else if (item.getItemId() == R.id.nav_browse) {
                getSupportActionBar().setTitle("Browse");
                loadBrowseFragment();
                return true;
            } else if (item.getItemId() == R.id.nav_data) {
                getSupportActionBar().setTitle("Data");
                loadDataFragment();
                return true;
            }
            return false;
        });

        // Check if we were launched from a notification
        handleNotificationIntent();
    }

    private void loadSessionFragment() {
        currentType = SessionManager.getInstance().getUserType();
        Log.d("UserType", "loadSessionFragment - Use Type: " + currentType);
        switch (currentType) {
            case PATIENT:
                replaceFragment(new PatientSessionFragment(), "SessionFragment");
                break;
            case THERAPIST:
                replaceFragment(new TherapistSessionFragment(), "SessionFragment");
                break;
            default:
                Intent intent = new Intent(this, WelcomeActivity.class);
                startActivity(intent);
                finish();
                break;
        }
    }

    private void loadDataFragment() {
        currentType = SessionManager.getInstance().getUserType();
        switch (currentType) {
            case PATIENT:
                replaceFragment(new PatientSearchFragment(), "SessionFragment");
                break;
            case THERAPIST:
                replaceFragment(new TherapistSearchFragment(), "SessionFragment");
                break;
            default:
                Intent intent = new Intent(this, WelcomeActivity.class);
                startActivity(intent);
                finish();
                break;
        }
    }

    private void loadBrowseFragment() {
        Fragment fragment = new BrowseFragment();
        replaceFragment(fragment, "BrowseFragment");
    }

    private void replaceFragment(Fragment fragment, String tag) {
        getSupportFragmentManager()
            .beginTransaction()
            .replace(R.id.fragmentContainer, fragment, tag)
            .commit();
    }

    @Override
    public void onReAuthRequested() {
    }

    @Override
    public void onPointerCaptureChanged(boolean hasCapture) {
        super.onPointerCaptureChanged(hasCapture);
    }

    private void handleNotificationIntent() {
        String dataId = getIntent().getStringExtra("data_id");
        String source = getIntent().getStringExtra("notification_source");

        if (dataId != null && "PROCESSED_DATA".equals(source)) {
            // Open the inbox activity directly
            Intent intent = new Intent(this, InboxActivity.class);
            intent.putExtra("data_id", dataId);
            intent.putExtra("notification_source", source);
            startActivity(intent);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh the pending data count
        ProcessedDataRepository.getInstance().refreshPendingData();
    }



    /** Test default notification using original helper method */
    private void sendTestNotification(String title, String body) {
        Log.d("MockNotification", "Sending default test notification");
        NotificationHelper helper = new NotificationHelper(this);
        helper.showNotification(title, body); // Calls the original method
        Toast.makeText(this, "Default notification sent!", Toast.LENGTH_SHORT).show();
    }

    /** Test deep-link notification USING the new NotificationHelper method */
    private void sendDeepLinkNotificationHelper(String title, String body, String dataId) {
        Log.d("MockNotification", "Sending deep-link notification via Helper: DataId='" + dataId + "'");

        Intent intent = new Intent(this, InboxActivity.class);
        intent.putExtra("notification_source", "SESSION_READY"); // Match the source check
        intent.putExtra("highlight_data_id", dataId); // Optional: pass ID
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int requestCode = (dataId != null) ? dataId.hashCode() : 1;
        PendingIntent pendingIntent = PendingIntent.getActivity(this, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationHelper helper = new NotificationHelper(this);
        helper.showNotificationWithPendingIntent(title, body, pendingIntent); // Call the overloaded method

        Toast.makeText(this, "Deep-link notification sent via Helper!", Toast.LENGTH_SHORT).show();
    }


}
