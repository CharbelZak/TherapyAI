package com.example.therapyai.ui;

import android.content.Intent;
import android.os.Bundle;

import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.R;
import com.example.therapyai.data.local.AuthCallback;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.LocalStorageManager;
import com.example.therapyai.ui.welcome.WelcomeActivity;

public class SplashActivity extends AppCompatActivity {
    private LocalStorageManager localStorageManager;
    private static final int SPLASH_DISPLAY_LENGTH = 2000; // 2 seconds

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        localStorageManager = TherapyAIApp.getInstance().getUserManager();

        // Initialize UI elements
        ImageView splashLogo = findViewById(R.id.splashLogo);
        TextView appName = findViewById(R.id.appName);
        ProgressBar loadingIndicator = findViewById(R.id.loadingIndicator);

        // Animations
        Animation fadeIn = AnimationUtils.loadAnimation(this, R.anim.fade_in);
        splashLogo.startAnimation(fadeIn);
        appName.startAnimation(fadeIn);
        loadingIndicator.startAnimation(fadeIn);

        // Initialize SessionManager
//        userManager = new UserManager(this);



        // Optional: Hide Action Bar
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        // Start authentication verification
        localStorageManager.verifyLoginStatus(new AuthCallback() {
            @Override
            public void onAuthSuccess() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        navigateToMainActivity();
                    }
                });
            }

            @Override
            public void onAuthFailure() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        navigateToWelcomeActivity();
                    }
                });
            }

            @Override
            public void onAuthError(final Exception e) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(SplashActivity.this, "Error verifying login. Please try again.", Toast.LENGTH_LONG).show();
                        navigateToWelcomeActivity();
                    }
                });
            }
        });
    }

    private void navigateToMainActivity() {
        Intent mainIntent = new Intent(SplashActivity.this, MainActivity.class);
        startActivity(mainIntent);
        finish();
    }

    private void navigateToWelcomeActivity() {
        Intent welcomeIntent = new Intent(SplashActivity.this, WelcomeActivity.class);
        startActivity(welcomeIntent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (localStorageManager != null) {
            localStorageManager.shutdown();
        }
    }

}
