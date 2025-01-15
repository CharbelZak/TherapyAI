package com.example.therapyai.ui.welcome;

import static com.example.therapyai.data.local.LocalStorageManager.PATIENT;
import static com.example.therapyai.data.local.LocalStorageManager.THERAPIST;

import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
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
import androidx.core.content.ContextCompat;

import com.example.therapyai.ui.MainActivity;
import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.LocalStorageManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Objects;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText emailEditText, passwordEditText;
    private MaterialButton loginButton;
    private TextView forgotPasswordTextView;
    private ProgressBar loginProgressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        Toolbar toolbar = findViewById(R.id.childToolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Login");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        // Initialize Views
        emailEditText = findViewById(R.id.loginEmailEditText);
        passwordEditText = findViewById(R.id.loginPasswordEditText);
        loginButton = findViewById(R.id.loginButton);
        forgotPasswordTextView = findViewById(R.id.forgotPasswordTextView);
        loginProgressBar = findViewById(R.id.loginProgressBar);


        // Handle Login
        loginButton.setOnClickListener(v -> {
            String email = Objects.requireNonNull(emailEditText.getText()).toString().trim();
            String password = Objects.requireNonNull(passwordEditText.getText()).toString().trim();

            showLoginTermsDialog(email, password);
        });

        // Show Forgot Password in a dialog
        forgotPasswordTextView.setOnClickListener(v -> showForgotPasswordDialog());
    }

    private void showLoginTermsDialog(String email, String password) {
        // Create a SpannableString for clickable terms and conditions link
        SpannableString termsText = new SpannableString("By logging in, you agree to our Terms and Conditions.");
        ClickableSpan clickableSpan = new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                // Open the full-screen dialog or activity for terms and conditions
                openTermsAndConditions();
            }

            @Override
            public void updateDrawState(TextPaint ds) {
                super.updateDrawState(ds);
                ds.setColor(ContextCompat.getColor(LoginActivity.this, R.color.primary_dark)); // Change link color
                ds.setUnderlineText(true); // Underline the text
            }
        };

        // Make "Terms and Conditions" clickable
        termsText.setSpan(clickableSpan, 32, 52, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        // Add the terms text in a TextView to AlertDialog
        TextView textView = new TextView(this);
        textView.setText(termsText);
        textView.setMovementMethod(LinkMovementMethod.getInstance());
        textView.setPadding(50, 20, 50, 20);
        textView.setTextSize(16);

        // Build the AlertDialog
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Terms and Conditions")
                .setView(textView)
                .setPositiveButton("Login", (dialog, which) -> {
                    // User accepts the terms
                    logInUser(email, password);
                })
                .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                .create()
                .show();
    }

    private void openTermsAndConditions() {
        FullScreenTermsDialogFragment dialog = new FullScreenTermsDialogFragment();
        dialog.show(getSupportFragmentManager(), "TermsDialog");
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

    public void logInUser(String email, String password) {
        loginProgressBar.setVisibility(View.VISIBLE);

        new Thread(() -> {
            try {
                String userType = VerifyLogin(email, password);

                Thread.sleep(1500); // Simulating network delay, TODO: remove this

                if (userType != null) {
                    // TODO: remove this later
                    runOnUiThread(() -> showUserTypeDialog(email, password));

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

    private void showUserTypeDialog(String email, String password) {
        new AlertDialog.Builder(this)
                .setTitle("User Type")
                .setMessage("Please select your user type")
                .setPositiveButton("Patient", (dialog, which) -> {
                    saveUserTypeAndNavigate(email, password, PATIENT);
                })
                .setNegativeButton("Therapist", (dialog, which) -> {
                    saveUserTypeAndNavigate(email, password, THERAPIST);
                })
                .setOnCancelListener(dialog -> {
                    // Optional: Handle case if user cancels dialog
                    Toast.makeText(this, "Please select a user type.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void saveUserTypeAndNavigate(String email, String password, String userType) {
        LocalStorageManager localStorageManager = TherapyAIApp.getInstance().getUserManager();
        localStorageManager.createLoginSession(email, password, userType);

        // Navigate to MainActivity
        navigateToMainActivity();
    }


}
