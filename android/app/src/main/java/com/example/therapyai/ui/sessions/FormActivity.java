package com.example.therapyai.ui.sessions;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.therapyai.R;
import com.example.therapyai.ui.sessions.defaultAudio.AudioRecordActivity;
import com.example.therapyai.ui.sessions.defaultAudio.Temp;
import com.github.gcacace.signaturepad.views.SignaturePad;

public class FormActivity extends AppCompatActivity {

    private RadioGroup radioGroup;
    private RadioButton radioYes, radioNo;
    private LinearLayout layoutYes, layoutNo;

    // "Yes" fields
    private EditText etPasscode;
    private Button btnScanQr;
    private boolean isQrScanned = false; // track if QR was successful

    // "No" fields
    private EditText etName, etAge;
    private CheckBox checkboxAccept;
    private SignaturePad signaturePad; // if using the library
    private Button btnClearSignature;

    // Common
    private Button btnStartSession;

    // TODO: set to valid values, passed from SessionActivity
    // TODO: add note adding / taking option, display taken notes
    //       for relevant sessions
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_DESCRIPTION = "extra_description";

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



        // Init references
        radioGroup = findViewById(R.id.radioGroup);
        radioYes = findViewById(R.id.radioYes);
        radioNo = findViewById(R.id.radioNo);

        layoutYes = findViewById(R.id.layoutYes);
        layoutNo = findViewById(R.id.layoutNo);

        etPasscode = findViewById(R.id.etPasscode);
        btnScanQr = findViewById(R.id.btnScanQr);

        etName = findViewById(R.id.etName);
        etAge = findViewById(R.id.etAge);
        checkboxAccept = findViewById(R.id.checkboxAccept);

        signaturePad = findViewById(R.id.signature_pad);
        signaturePad.setSaveEnabled(false);

        btnClearSignature = findViewById(R.id.btnClearSignature);

        btnStartSession = findViewById(R.id.btnStartSession);

        // Preselect "Yes" as stated, so we set it checked
        radioYes.setChecked(true);
        layoutYes.setVisibility(View.VISIBLE);
        layoutNo.setVisibility(View.GONE);

        // Listeners
        setupListeners();
        updateStartSessionButton(); // to handle initial enable/disable
    }

    private void setupListeners() {
        // Radio group: show/hide layouts
        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.radioYes) {
                layoutYes.setVisibility(View.VISIBLE);
                layoutNo.setVisibility(View.GONE);
                resetNoFields(); // clear out the "No" form fields if switching
            } else {
                layoutYes.setVisibility(View.GONE);
                layoutNo.setVisibility(View.VISIBLE);
                resetYesFields(); // clear out passcode, QR if switching
            }
            updateStartSessionButton();
        });

        // Passcode input: enable "Scan QR" if 6 digits typed
        etPasscode.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { /* no-op */ }
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { /* no-op */ }
            @Override
            public void afterTextChanged(Editable s) {
                if (s.length() == 6) {
                    btnScanQr.setEnabled(true);
                } else {
                    btnScanQr.setEnabled(false);
                }
                updateStartSessionButton();
            }
        });

        btnScanQr.setOnClickListener(v -> {
            // Here you would launch a QR scanning activity / library TODO: migrate functionality
            // If scanning is successful:
            isQrScanned = true;
            Toast.makeText(this, "QR Scanned Successfully!", Toast.LENGTH_SHORT).show();
            updateStartSessionButton();
        });

        // "No" layout watchers
        // watch text changes or check fields manually when user clicks Start
        // For now, i didnt add watchers to every field, but we could do so
        // similar to how we did for the passcode.
        checkboxAccept.setOnCheckedChangeListener((buttonView, isChecked) -> updateStartSessionButton());

        // SignaturePad listeners (using gcacace library)
        signaturePad.setOnSignedListener(new SignaturePad.OnSignedListener() {
            @Override
            public void onStartSigning() { }
            @Override
            public void onSigned() {
                updateStartSessionButton();
            }
            @Override
            public void onClear() {
                updateStartSessionButton();
            }
        });

        btnClearSignature.setOnClickListener(v -> {
            signaturePad.clear();
            updateStartSessionButton();
        });

        // Start Session
        btnStartSession.setOnClickListener(v -> {
            if (isFormValid()) {
                // Either do final checks or pass data, then start next activity
                goToAudioRecordingActivity();
            } else {
                Toast.makeText(this, "Please complete all required steps!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void resetYesFields() {
        etPasscode.setText("");
        btnScanQr.setEnabled(false);
        isQrScanned = false;
        signaturePad.setSaveEnabled(true);
    }

    private void resetNoFields() {
        etName.setText("");
        etAge.setText("");
        checkboxAccept.setChecked(false);
        signaturePad.clear();
        signaturePad.setSaveEnabled(false);
    }

    /**
     * Determines whether the "Start Session" button should be enabled.
     * This is a quick check – if "Yes" is selected, we need 6-digit passcode and a successful QR scan.
     * If "No" is selected, we need all required fields, disclaimers accepted, and signature captured.
     */
    private void updateStartSessionButton() {
        btnStartSession.setEnabled(isFormValid());
    }

    /**
     * Checks validity of the form based on which radio button is selected.
     */
    private boolean isFormValid() {
        if (radioYes.isChecked()) {
            // "Yes" path → passcode is 6 digits and QR scanned
            String passcode = etPasscode.getText().toString().trim();
            if (passcode.length() == 6 && isQrScanned) {
                return true;
            } else {
                return false;
            }
        } else {
            // "No" path → all fields filled, disclaimers accepted, signature captured
            String name = etName.getText().toString().trim();
            String age = etAge.getText().toString().trim();
            boolean disclaimersAccepted = checkboxAccept.isChecked();

            // Check signature: e.g. check if signaturePad is blank
            boolean hasSignature = !signaturePad.isEmpty();

            // minimal check
            return !name.isEmpty()
                    && !age.isEmpty()
                    && disclaimersAccepted
                    && hasSignature;
        }
    }

    private void goToAudioRecordingActivity() {
        // Save or pass any relevant data from form
        // Then start the AudioRecordActivity
        Intent intent = new Intent(FormActivity.this, Temp.class);
        startActivity(intent);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();  // This will behave like the back button
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}

