package com.example.therapyai.ui;

import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;


import com.example.therapyai.BaseSignedActivity;
import com.example.therapyai.R;


import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.ui.fragments.patient.PatientSearchFragment;
import com.example.therapyai.ui.fragments.patient.PatientSessionFragment;
import com.example.therapyai.ui.fragments.therapist.TherapistSessionFragment;
import com.example.therapyai.ui.fragments.therapist.TherapistSearchFragment;

import com.example.therapyai.ui.welcome.WelcomeActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;


import com.example.therapyai.ui.fragments.BrowseFragment;

public class MainActivity extends BaseSignedActivity {

    private SessionManager.UserType currentType;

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


        BottomNavigationView bottomNavigation = findViewById(R.id.bottomNavigation);
        Toolbar toolbar = findViewById(R.id.mainToolbar);
        setSupportActionBar(toolbar);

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
}
