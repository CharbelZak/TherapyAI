package com.example.therapyai.ui;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;


import com.example.therapyai.R;


import com.example.therapyai.ui.fragments.patient.PatientSearchFragment;
import com.example.therapyai.ui.fragments.patient.PatientSessionFragment;
import com.example.therapyai.ui.fragments.therapist.TherapistSessionFragment;
import com.example.therapyai.ui.fragments.therapist.TherapistSearchFragment;
//import com.example.therapyai.ui.fragments.worker.WorkerSearchFragment;
//import com.example.therapyai.ui.fragments.worker.WorkerSessionFragment;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.LocalStorageManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;


import com.example.therapyai.ui.fragments.BrowseFragment;

public class MainActivity extends AppCompatActivity {

    private int userType;
    private LocalStorageManager localStorageManager;

    @SuppressLint("NonConstantResourceId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // block screen shots
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );

        setContentView(R.layout.activity_main);
        localStorageManager = TherapyAIApp.getInstance().getUserManager();
        userType = localStorageManager.getUserTypeInt();
        // log with logcat usertype
        Log.d("UserType", "Use Type: " + userType);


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
        int fUserType = localStorageManager.getUserTypeInt();
        Fragment fragment;
        switch (fUserType) {
            case LocalStorageManager.PATIENT_INT: // UserManager.APOTROPOS_INT == UserManager.PATIENT_INT
                fragment = new PatientSessionFragment();
                break;
//            case UserManager.APOTROPOS_INT:
//                fragment = new PatientSessionFragment();
//                break;
            case LocalStorageManager.THERAPIST_INT:
//                fragment = new TherapistSessionFragment();
                fragment = new TherapistSessionFragment();
                break;
//            case LocalStorageManager.WORKER_INT:
//                fragment = new WorkerSessionFragment();
//                break;
            default:
                fragment = new PatientSessionFragment(); // TODO: replace with error
                break;

        }
        replaceFragment(fragment, "SessionFragment");
    }

    private void loadDataFragment() {
        int fUserType = localStorageManager.getUserTypeInt();
        Fragment fragment;
        switch (fUserType) {
            case LocalStorageManager.PATIENT_INT: // UserManager.APOTROPOS_INT == UserManager.PATIENT_INT
                fragment = new PatientSearchFragment();
                break;
//            case UserManager.APOTROPOS_INT:
//                fragment = new PatientSessionFragment();
//                break;
            case LocalStorageManager.THERAPIST_INT:
                fragment = new TherapistSearchFragment();
                break;
//            case LocalStorageManager.WORKER_INT:
//                fragment = new WorkerSearchFragment();
//                break;
            default:
                fragment = new PatientSearchFragment(); // TODO: replace with error
                break;

        }
        replaceFragment(fragment, "DataFragment");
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
    protected void onDestroy() {
        super.onDestroy();
        if (!isChangingConfigurations()) { // if activity is being destroyed and not recreated
            localStorageManager.logout();
        }
    }
//
//    @Override
//    protected void onPause() {
//        localStorageManager.destroy();
//        super.onPause();
//    }

    @Override
    protected void onResume() {
        super.onResume();
        userType = localStorageManager.getUserTypeInt();
        Log.d("UserType", "Updated user type in onResume: " + userType);
    }


//    @Override
//    public void onBackPressed() {
//        // Prevent going back to the splash screen
//        super.onBackPressed();
//        moveTaskToBack(true);
//        super.onDestroy();
//    }

}
