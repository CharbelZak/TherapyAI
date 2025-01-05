package com.example.therapyai.ui.welcome;

import static com.example.therapyai.data.local.LocalStorageManager.PATIENT;
import static com.example.therapyai.data.local.LocalStorageManager.THERAPIST;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.therapyai.ui.MainActivity;
import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.LocalStorageManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Objects;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText emailEditText, passwordEditText;
    private CheckBox stayLoggedInCheckBox;
    private MaterialButton loginButton;
    private TextView goToSignUpTextView, loginTermsTextView, forgotPasswordTextView;
    private ProgressBar loginProgressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        Toolbar toolbar = findViewById(R.id.childToolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Login");
        }

        // Initialize Views
        emailEditText = findViewById(R.id.loginEmailEditText);
        passwordEditText = findViewById(R.id.loginPasswordEditText);
        stayLoggedInCheckBox = findViewById(R.id.stayLoggedInCheckBox);
        loginButton = findViewById(R.id.loginButton);
        goToSignUpTextView = findViewById(R.id.goToSignUpTextView);
        loginTermsTextView = findViewById(R.id.loginTermsTextView);
        forgotPasswordTextView = findViewById(R.id.forgotPasswordTextView);
        loginProgressBar    = findViewById(R.id.loginProgressBar);


        // Handle Login
        loginButton.setOnClickListener(v -> {
            String email = Objects.requireNonNull(emailEditText.getText()).toString().trim();
            String password = Objects.requireNonNull(passwordEditText.getText()).toString().trim();
            boolean stayLoggedIn = stayLoggedInCheckBox.isChecked();

            logInUser(email, password, stayLoggedIn);
        });

        // Navigate to SignUpActivity
        goToSignUpTextView.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, SignUpActivity.class);
            startActivity(intent);
        });

        // Show Terms and Conditions in a dialog
        loginTermsTextView.setOnClickListener(v -> showTermsDialog());
        // Show Forgot Password in a dialog
        forgotPasswordTextView.setOnClickListener(v -> showForgotPasswordDialog());
    }

    private void showTermsDialog() {
        // For simplicity, an AlertDialog.
        // Or we could use a custom layout in a Dialog/Fragment.
        // idk either way, change later according to HIPAA and more
        new AlertDialog.Builder(this)
                .setTitle("Terms & Conditions")
                .setMessage("Here are the terms and conditions of our app...")
                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void showForgotPasswordDialog() {
        // same idea as the terms dialog
        new AlertDialog.Builder(this)
                .setTitle("Forgot Password")
                .setMessage("Here we will build some fields to reset your password...")
                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss())
                .show();
    }


    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            // "Up" arrow tapped in SignUpActivity
            // Jump directly to WelcomeActivity, ignoring any normal back stack layering.
            Intent intent = new Intent(this, WelcomeActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public void logInUser(String email, String password, boolean stayLoggedIn) {
        loginProgressBar.setVisibility(View.VISIBLE);

        new Thread(() -> {
            try {
                String userType = VerifyLogin(email, password);

                Thread.sleep(1500); // Simulating network delay, TODO: remove this

                if (userType != null) {
                    // TODO: remove this later
                    runOnUiThread(() -> showUserTypeDialog(email, password, stayLoggedIn));

                    // TODO: uncomment when VerifyLogin is implemented
//                    UserManager userManager = TherapyAIApp.getInstance().getUserManager();
//                    userManager.createLoginSession(email, password, stayLoggedIn, userType);
//
//                    // Navigate to MainActivity
//                    runOnUiThread(this::navigateToMainActivity);
                } else {
                    // Invalid credentials
                    runOnUiThread(() ->
                            Toast.makeText(this,
                                    "Invalid credentials. Please try again.",
                                    Toast.LENGTH_LONG).show()
                    );
                }
            } catch (Exception e) { // TODO: check why InterruptedException doesnt work
                e.printStackTrace();
            } finally {
                // Hide the ProgressBar on the main (UI) thread
                runOnUiThread(() -> loginProgressBar.setVisibility(View.GONE));
            }
        }).start();
    }

    private void navigateToMainActivity() {
        Intent intent = new Intent(LoginActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish(); // close LoginActivity
    }

    /**
     * verifies with remote Data base the user's credentials.
     * @param email
     * @param password
     * @return the user type if the user is valid, -1 otherwise
     * */
    private String VerifyLogin(String email, String password) { // TODO: Implement actual verification logic with our cloud database
        if (email.equals("admin") && password.equals("admin")) {
            return PATIENT;
        }
        return null;
    }

    private void showUserTypeDialog(String email, String password, boolean stayLoggedIn) {
        new AlertDialog.Builder(this)
                .setTitle("User Type")
                .setMessage("Please select your user type")
                .setPositiveButton("Patient", (dialog, which) -> {
                    saveUserTypeAndNavigate(email, password, stayLoggedIn, PATIENT);
                })
                .setNegativeButton("Therapist", (dialog, which) -> {
                    saveUserTypeAndNavigate(email, password, stayLoggedIn, THERAPIST);
                })
                .setOnCancelListener(dialog -> {
                    // Optional: Handle case if user cancels dialog
                    Toast.makeText(this, "Please select a user type.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void saveUserTypeAndNavigate(String email, String password, boolean stayLoggedIn, String userType) {
        LocalStorageManager localStorageManager = TherapyAIApp.getInstance().getUserManager();
        localStorageManager.createLoginSession(email, password, stayLoggedIn, userType);

        // Navigate to MainActivity
        navigateToMainActivity();
    }


}
