//package com.example.therapyai.ui.welcome;
//
//import static com.example.therapyai.data.local.LocalStorageManager.APOTROPOS;
//
//import android.content.Intent;
//import android.os.Bundle;
//import android.view.MenuItem;
//import android.view.View;
//import android.widget.AdapterView;
//import android.widget.ArrayAdapter;
//import android.widget.RadioButton;
//import android.widget.RadioGroup;
//import android.widget.Spinner;
//import android.widget.TextView;
//
//import androidx.annotation.NonNull;
//import androidx.appcompat.app.AlertDialog;
//import androidx.appcompat.app.AppCompatActivity;
//import androidx.appcompat.widget.Toolbar;
//
//import com.example.therapyai.R;
//import com.google.android.material.button.MaterialButton;
//import com.google.android.material.textfield.TextInputEditText;
//import com.google.android.material.textfield.TextInputLayout;
//
//
//public class SignUpActivity extends AppCompatActivity {
//
//    private TextInputEditText nameEditText, emailEditText, passwordEditText;
//    private Spinner roleSpinner;
//    private TextInputLayout patientNameInputLayout;
//    private TextInputEditText patientNameEditText;
//    private RadioGroup patientAccountRadioGroup;
//    private RadioButton radioPatientHasAccountYes;
//    private TextInputLayout patientEmailInputLayout;
//    private MaterialButton signUpButton;
//    private TextView goToLoginTextView, signUpTermsTextView;
//
//    @Override
//    protected void onCreate(Bundle savedInstanceState) {
//        super.onCreate(savedInstanceState);
//        setContentView(R.layout.activity_signup);
//
//
//        Toolbar toolbar = findViewById(R.id.childToolbar);
//        setSupportActionBar(toolbar);
//        if (getSupportActionBar() != null) {
//            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
//             getSupportActionBar().setTitle("Sign-Up");
//        }
//
//        nameEditText             = findViewById(R.id.signUpNameEditText);
//        emailEditText            = findViewById(R.id.signUpEmailEditText);
//        passwordEditText         = findViewById(R.id.signUpPasswordEditText);
//        roleSpinner              = findViewById(R.id.roleSpinner);
//        patientNameInputLayout   = findViewById(R.id.patientNameInputLayout);
//        patientNameEditText      = findViewById(R.id.patientNameEditText);
//        patientAccountRadioGroup = findViewById(R.id.patientAccountRadioGroup);
//        radioPatientHasAccountYes= findViewById(R.id.radioPatientHasAccountYes);
//        patientEmailInputLayout  = findViewById(R.id.patientEmailInputLayout);
//        signUpButton             = findViewById(R.id.signUpButton);
//        goToLoginTextView        = findViewById(R.id.goToLoginTextView);
//        signUpTermsTextView      = findViewById(R.id.signUpTermsTextView);
//
//        // Spinner Setup
//        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
//                this,
//                R.array.roles_array,   // from strings.xml
//                android.R.layout.simple_spinner_item
//        );
//        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
//        roleSpinner.setAdapter(adapter);
//
//        // Hide aptro-related fields initially
//        showAptroFields(false);
//
//        // Respond to spinner selection
//        roleSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
//            @Override
//            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
//                String selectedRole = parent.getItemAtPosition(position).toString();
//                if (APOTROPOS.equalsIgnoreCase(selectedRole)) {
//                    // Show fields for aptro
//                    showAptroFields(true);
//                } else {
//                    // Hide aptro fields
//                    showAptroFields(false);
//                }
//            }
//
//            @Override
//            public void onNothingSelected(AdapterView<?> parent) {
//                // Do nothing here
//            }
//        });
//
//        // Also handle the patient account radio group
//        patientAccountRadioGroup.setOnCheckedChangeListener((group, checkedId) -> {
//            if (checkedId == R.id.radioPatientHasAccountYes) {
//                patientEmailInputLayout.setVisibility(View.VISIBLE);
//            } else {
//                patientEmailInputLayout.setVisibility(View.GONE);
//            }
//        });
//
//        // Handle Sign Up
//        signUpButton.setOnClickListener(v -> {
//            String name     = nameEditText.getText().toString().trim();
//            String email    = emailEditText.getText().toString().trim();
//            String password = passwordEditText.getText().toString().trim();
//            String role     = roleSpinner.getSelectedItem().toString();
//
//            // If aptro
//            if (APOTROPOS.equalsIgnoreCase(role)) {
//                String patientName = patientNameEditText.getText().toString().trim();
//                boolean hasAccount = (patientAccountRadioGroup.getCheckedRadioButtonId() == R.id.radioPatientHasAccountYes);
//                String patientEmail = null;
//                if (hasAccount) {
//                    patientEmail = ((TextInputEditText) findViewById(R.id.patientEmailEditText))
//                            .getText().toString().trim();
//                }
//                // TODO: Validate aptro info & sign up logic
//            } else {
//                // Normal sign up logic for patient / therapist / take carer
//            }
//
//            // TODO: Perform overall sign-up flow with your backend/Firebase/etc.
//        });
//
//        // Go to login
//        goToLoginTextView.setOnClickListener(v -> {
//            Intent intent = new Intent(SignUpActivity.this, LoginActivity.class);
//            startActivity(intent);
//        });
//
//        // Terms and Conditions - TODO: remove later?
//        signUpTermsTextView.setOnClickListener(v -> showTermsDialog());
//    }
//
//    private void showAptroFields(boolean show) {
//        if (show) {
//            patientNameInputLayout.setVisibility(View.VISIBLE);
//            patientAccountRadioGroup.setVisibility(View.VISIBLE);
//            // If the user picks "Yes", we show the email
//            // If no option is selected yet, keep it hidden until user picks yes
//            if (radioPatientHasAccountYes.isChecked()) {
//                patientEmailInputLayout.setVisibility(View.VISIBLE);
//            }
//        } else {
//            patientNameInputLayout.setVisibility(View.GONE);
//            patientAccountRadioGroup.setVisibility(View.GONE);
//            patientEmailInputLayout.setVisibility(View.GONE);
//        }
//    }
//
//    private void showTermsDialog() {
//        // same as in the login activity
//        new AlertDialog.Builder(this)
//                .setTitle("Terms & Conditions")
//                .setMessage("Here are the terms and conditions of our app...")
//                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss())
//                .show();
//    }
//
//
//    @Override
//    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
//        if (item.getItemId() == android.R.id.home) {
//            // "Up" arrow tapped in SignUpActivity
//            // Jump directly to WelcomeActivity, ignoring any normal back stack layering.
//            Intent intent = new Intent(this, WelcomeActivity.class);
//            // so that if there’s an existing WelcomeActivity in the stack, we reuse it:
//            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
//            startActivity(intent);
//            finish(); // close SignUpActivity
//            return true;
//        }
//        return super.onOptionsItemSelected(item);
//    }
//}
//
