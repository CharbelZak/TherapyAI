package com.example.therapyai;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.util.Log;


import com.example.therapyai.fragments.*;


import com.example.therapyai.userService.TherapyAIApp;
import com.example.therapyai.userService.UserManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;


import com.example.therapyai.fragments.PatientBrowseFragment;

public class MainActivity extends AppCompatActivity {

    private boolean isPatient;
    private UserManager userManager;

    @SuppressLint("NonConstantResourceId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        userManager = TherapyAIApp.getInstance().getUserManager();

        isPatient = userManager.isPatient();
        // log with logcat usertype
        Log.d("UserType", "isPatient: " + String.valueOf(isPatient));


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
        Fragment fragment = isPatient
                ? new PatientSessionFragment()
                : new TherapistSessionFragment();
        replaceFragment(fragment, "SessionFragment");
    }

    private void loadDataFragment() {
        Fragment fragment = isPatient
                ? new PatientSearchFragment()
                : new TherapistSearchFragment();
        replaceFragment(fragment, "DataFragment");
    }

    private void loadBrowseFragment() {
        Fragment fragment = isPatient
                ? new PatientBrowseFragment()
                : new TherapistBrowseFragment();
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
        userManager.destroy();
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        userManager.destroy();
        super.onPause();
    }



//    @Override
//    public void onBackPressed() {
//        // Prevent going back to the splash screen
//        super.onBackPressed();
//        moveTaskToBack(true);
//        super.onDestroy();
//    }




}
