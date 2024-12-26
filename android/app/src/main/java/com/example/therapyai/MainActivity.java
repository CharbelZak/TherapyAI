package com.example.therapyai;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.os.Bundle;

import com.example.therapyai.fragments.*;


import com.example.therapyai.userService.UserManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import com.example.therapyai.fragments.PatientBrowseFragment;

public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNavigation;
    private boolean isTherapist;
    private UserManager userManager;

    @SuppressLint("NonConstantResourceId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // You could set a theme or style matching Todoist's dark layout
        setContentView(R.layout.activity_main);

        // Suppose we get user type from SharedPreferences or from an Intent
        SharedPreferences prefs = getSharedPreferences("my_app_prefs", MODE_PRIVATE);
        String userType = prefs.getString("user_type", "patient");
        isTherapist = "therapist".equalsIgnoreCase(userType);

        bottomNavigation = findViewById(R.id.bottomNavigation);
        userManager = new UserManager(this);

        // If no previous state, open default tab
        if (savedInstanceState == null) {
            bottomNavigation.setSelectedItemId(R.id.nav_session);
            loadSessionFragment();
        }

        bottomNavigation.setOnItemSelectedListener(item -> { // cant switch case because R.id.nav_session is not a constant
            if (item.getItemId() == R.id.nav_session){
                loadSessionFragment();
                return true;
            } else if (item.getItemId() == R.id.nav_browse) {
                loadBrowseFragment();
                return true;
            } else if (item.getItemId() == R.id.nav_data) {
                loadDataFragment();
                return true;
            }
            return false;
        });
    }

    private void loadSessionFragment() {
        Fragment fragment = isTherapist
                ? new TherapistSessionFragment()
                : new PatientSessionFragment();
        replaceFragment(fragment, "SessionFragment");
    }

    private void loadDataFragment() {
        Fragment fragment = isTherapist
                ? new TherapistDataFragment()
                : new PatientDataFragment();
        replaceFragment(fragment, "DataFragment");
    }

    private void loadBrowseFragment() {
        Fragment fragment = isTherapist
                ? new TherapistBrowseFragment()
                : new PatientBrowseFragment();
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


    private void logOut() {
        SharedPreferences prefs = getSharedPreferences("my_app_prefs", MODE_PRIVATE);
        prefs.edit().clear().apply();
        finish();
    }


}
