package com.example.therapyai.ui.welcome;

import static com.example.therapyai.data.local.SessionManager.UserType.PATIENT;
import static com.example.therapyai.data.local.SessionManager.UserType.THERAPIST;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.MenuItem;
import android.view.View;

import android.view.inputmethod.InputMethodManager;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.repository.AuthRepository;
import com.example.therapyai.ui.MainActivity;
import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Objects;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText emailEditText, passwordEditText;
    private MaterialButton loginButton;
    private TextView forgotPasswordTextView;
    private ProgressBar loginProgressBar;

    private AuthRepository authRepository;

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

        authRepository = TherapyAIApp.getInstance().getAuthRepository();

        // Initialize Views
        emailEditText = findViewById(R.id.loginEmailEditText);
        passwordEditText = findViewById(R.id.loginPasswordEditText);
        loginButton = findViewById(R.id.loginButton);
        forgotPasswordTextView = findViewById(R.id.forgotPasswordTextView);
        loginProgressBar = findViewById(R.id.loginProgressBar);


        // Handle Login
        loginButton.setOnClickListener(v -> {
            hideKeyboard();
            String email = Objects.requireNonNull(emailEditText.getText()).toString().trim();
            String password = Objects.requireNonNull(passwordEditText.getText()).toString().trim();

            showLoginTermsDialog(email, password);
        });

        // Show Forgot Password in a dialog
        forgotPasswordTextView.setOnClickListener(v -> showForgotPasswordDialog());
    }

    private void showLoginTermsDialog(String email, String password) {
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

        authRepository.login(email, password, new AuthRepository.LoginCallback() {
            @Override
            public void onSuccess(boolean success) {
                runOnUiThread(() -> {
                    loginProgressBar.setVisibility(View.GONE);
                    showUserTypeDialog(); // TODO: remove later
                    // e.g., store token or open next screen
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    loginProgressBar.setVisibility(View.GONE);
                    Toast.makeText(LoginActivity.this, "Login error: " + error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void navigateToMainActivity() {
        Intent intent = new Intent(LoginActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish(); // close LoginActivity
    }

    // TODO: Implement actual verification logic with our cloud database
    private SessionManager.UserType VerifyLogin(String email, String password) {
        if (email != null && password != null && !email.isEmpty() && !password.isEmpty()) {
            return PATIENT;
        }
        return null;
    }

    private void showUserTypeDialog() { // TODO: remove later
        new AlertDialog.Builder(this)
                .setTitle("User Type")
                .setMessage("Please select your user type")
                .setPositiveButton("Patient", (dialog, which) -> {
                    saveUserTypeAndNavigate(PATIENT);
                })
                .setNegativeButton("Therapist", (dialog, which) -> {
                    saveUserTypeAndNavigate(THERAPIST);
                })
                .setOnCancelListener(dialog -> {
                    // Optional: Handle case if user cancels dialog
                    Toast.makeText(this, "Please select a user type.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void saveUserTypeAndNavigate(SessionManager.UserType userType) {
        SessionManager.getInstance().setUserType(userType);
        navigateToMainActivity();
    }

    private void hideKeyboard() {
        View view = this.getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

}
