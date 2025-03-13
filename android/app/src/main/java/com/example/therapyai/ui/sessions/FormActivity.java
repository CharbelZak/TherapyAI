package com.example.therapyai.ui.sessions;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.therapyai.R;
import com.example.therapyai.ui.sessions.defaultAudio.AudioRecordActivity;
import com.example.therapyai.utils.AESUtil;
import com.example.therapyai.utils.DateInputMask;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class FormActivity extends AppCompatActivity {

    private RadioGroup radioGroup;
    private RadioButton radioQrCode, radioManual;
    private LinearLayout layoutQrCode, layoutManual;

    // QR Code fields
    private TextInputEditText etPasscode;
    private Button btnScanQr;
    private TextView tvQrStatus;
    private TextView tvPassCodeStatus;
    private boolean isQrScanned = false;
    private String encryptedQrData = null;

    // Manual Entry fields
    private TextInputEditText etFirstName, etLastName, etPatientId, etDateOfBirth;
    private CheckBox checkboxAccept;

    // Common
    private Button btnStartSession;

    // Activity Result Launcher for QR scanning
    private ActivityResultLauncher<Intent> qrScanLauncher;

    // Extra keys
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_DESCRIPTION = "extra_description";
    public static final String EXTRA_PATIENT_DATA = "extra_patient_data";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_session_form);

        // Get the title and description from the intent
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String description = getIntent().getStringExtra(EXTRA_DESCRIPTION);

        Toolbar toolbar = findViewById(R.id.childToolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        // Register QR scan result handler
        registerQrScanResultHandler();

        // Initialize UI references
        initViews();

        // Set up the form listeners
        setupListeners();

        // Initial state (no selection)
        updateStartSessionButton();
    }

    private void registerQrScanResultHandler() {
        qrScanLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        // Get the encrypted data from QR scan
                        encryptedQrData = result.getData().getStringExtra("ENCRYPTED_DATA");
                        if (encryptedQrData != null && !encryptedQrData.isEmpty()) {
                            isQrScanned = true;
                            tvQrStatus.setText("✓ QR code scanned successfully");
                            tvQrStatus.setVisibility(View.VISIBLE);
                            updateStartSessionButton();
                        } else {
                            Toast.makeText(this, "Failed to get data from QR code", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(this, "QR scan cancelled or failed", Toast.LENGTH_SHORT).show();
                    }
                }
        );
    }

    private void initViews() {
        // Radio options
        radioGroup = findViewById(R.id.radioGroup);
        radioQrCode = findViewById(R.id.radioQrCode);
        radioManual = findViewById(R.id.radioManual);

        // Layouts
        layoutQrCode = findViewById(R.id.layoutQrCode);
        layoutManual = findViewById(R.id.layoutManual);

        // QR Code fields
        etPasscode = findViewById(R.id.etPasscode);
        btnScanQr = findViewById(R.id.btnScanQr);
        tvQrStatus = findViewById(R.id.tvQrStatus);
        tvPassCodeStatus = findViewById(R.id.tvPassCodeStatus);

        // Manual entry fields
        etFirstName = findViewById(R.id.etFirstName);
        etLastName = findViewById(R.id.etLastName);
        etDateOfBirth = findViewById(R.id.etDateOfBirth);
        etPatientId = findViewById(R.id.etPatientId);
        checkboxAccept = findViewById(R.id.checkboxAccept);

        // Common
        btnStartSession = findViewById(R.id.btnStartSession);
    }

    private void setupListeners() {
        // Radio group: show/hide layouts
        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.radioQrCode) {
                layoutQrCode.setVisibility(View.VISIBLE);
                layoutManual.setVisibility(View.GONE);
                resetManualFields();
            } else if (checkedId == R.id.radioManual) {
                layoutQrCode.setVisibility(View.GONE);
                layoutManual.setVisibility(View.VISIBLE);
                resetQrFields();
            }
            updateStartSessionButton();
        });

        // QR scan button
        btnScanQr.setOnClickListener(v -> launchQrScanner());

        // Passcode input listener
        etPasscode.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { /* no-op */ }
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { /* no-op */ }
            @Override
            public void afterTextChanged(Editable s) {
                updateStartSessionButton();
            }
        });

        // Manual entry field watchers (simplified for brevity)
        TextWatcher manualFieldWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { /* no-op */ }
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { /* no-op */ }
            @Override
            public void afterTextChanged(Editable s) {
                updateStartSessionButton();
            }
        };

        etFirstName.addTextChangedListener(manualFieldWatcher);
        etLastName.addTextChangedListener(manualFieldWatcher);
        etPatientId.addTextChangedListener(manualFieldWatcher);

        etDateOfBirth.setInputType(InputType.TYPE_CLASS_NUMBER);
        etDateOfBirth.addTextChangedListener(new DateInputMask(etDateOfBirth));

        etDateOfBirth.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                // If the field is completely empty, display "DD/MM/YYYY"
                String currentText = etDateOfBirth.getText().toString().trim();
                if (currentText.isEmpty()) {
                    etDateOfBirth.setText("DD/MM/YYYY");
                    // Optionally place the cursor at the start
                    etDateOfBirth.setSelection(0);
                }
            }
        });

        checkboxAccept.setOnCheckedChangeListener((buttonView, isChecked) -> updateStartSessionButton());

        // Start Session button
        btnStartSession.setOnClickListener(v -> {
            if (isFormValid()) {
                if (radioQrCode.isChecked()) {
                    // Try to decrypt the QR code data with the entered passcode
                    String passcode = etPasscode.getText().toString().trim();
                    decryptAndProceed(encryptedQrData, passcode);
                } else {
                    // Manual entry - proceed directly
                    proceedWithManualData();
                }
            } else {
                Toast.makeText(this, "Please complete all required fields", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void launchQrScanner() {
        Intent intent = new Intent(this, ScanQRActivity.class);
        qrScanLauncher.launch(intent);
    }

    private void decryptAndProceed(String encryptedData, String passcode) {
        try {
            String decryptedData = AESUtil.decrypt(encryptedData, passcode);
            // If decryption succeeds, proceed with the decrypted data
            proceedWithQrData(decryptedData);
        } catch (Exception e) {
            e.printStackTrace();
            tvPassCodeStatus.setText("✗ PIN and QR code don't match");
            tvPassCodeStatus.setVisibility(View.VISIBLE);
            Toast.makeText(this, "Decryption failed. Invalid passcode or QR code.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void proceedWithQrData(String decryptedData) {
        Intent intent = new Intent(this, AudioRecordActivity.class);
        intent.putExtra(EXTRA_PATIENT_DATA, decryptedData);
        startActivity(intent);
        finish();
    }

    private void proceedWithManualData() {
        String patientData = String.format("%s|%s|%s|%s",
                etFirstName.getText().toString().trim(),
                etLastName.getText().toString().trim(),
                etDateOfBirth.getText().toString().trim(),
                etPatientId.getText().toString().trim());

        if (!checkboxAccept.isChecked()) {
            Toast.makeText(this, "Please accept the terms and conditions", Toast.LENGTH_SHORT).show();
        if (etPatientId.getText().toString().trim().length() != 9){
            Toast.makeText(this, "Please enter a valid patient ID", Toast.LENGTH_SHORT).show();}
        }
        if (!etDateOfBirth.getText().toString().trim().matches("^[0-9/]+$"))
        {
            Toast.makeText(this, "Please enter a valid date of birth", Toast.LENGTH_SHORT).show();
        }
        if (etFirstName.getText().toString().trim().isEmpty() || etLastName.getText().toString().trim().isEmpty())
        {
            Toast.makeText(this, "Please enter a valid first and last name", Toast.LENGTH_SHORT).show();
        }


        Intent intent = new Intent(this, AudioRecordActivity.class);
        intent.putExtra(EXTRA_PATIENT_DATA, patientData);
        startActivity(intent);
        finish();
    }

    private void resetQrFields() {
        etPasscode.setText("");
        isQrScanned = false;
        encryptedQrData = null;
        tvQrStatus.setVisibility(View.GONE);
        tvPassCodeStatus.setVisibility(View.GONE);
    }

    private void resetManualFields() {
        etFirstName.setText("");
        etLastName.setText("");
        etDateOfBirth.setText("");
        etPatientId.setText("");
        checkboxAccept.setChecked(false);
    }

    private void updateStartSessionButton() {
        btnStartSession.setEnabled(isFormValid());
    }

    private boolean isFormValid() {
        // First check if any option is selected
        if (!radioQrCode.isChecked() && !radioManual.isChecked()) {
            return false;
        }

        if (radioQrCode.isChecked()) {
            // QR path: QR scanned and 6-digit passcode entered
            return isQrScanned && etPasscode.getText().toString().trim().length() == 6;
        } else {
            // Manual path: all fields filled and checkbox accepted
            return !etFirstName.getText().toString().trim().isEmpty()
                    && !etLastName.getText().toString().trim().isEmpty()
                    && !etDateOfBirth.getText().toString().trim().isEmpty()
                    && !etPatientId.getText().toString().trim().isEmpty()
                    && checkboxAccept.isChecked();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

}