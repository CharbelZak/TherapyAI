package com.example.therapyai.ui.sessions.session;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import com.example.therapyai.R;
import com.example.therapyai.data.local.models.CardItem;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.ui.sessions.ScanQRActivity;
import com.example.therapyai.ui.viewmodels.SessionViewModel;
import com.example.therapyai.util.AESUtil;
import com.example.therapyai.util.DateInputMask;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Objects;

public class FormFragment extends Fragment {

    private static final String TAG = "FormFragment";

    private RadioGroup radioGroup;
    private RadioButton radioQrCode, radioManual;
    private LinearLayout layoutQrCode, layoutManual;
    private TextInputEditText etPasscode;
    private Button btnScanQr;
    private TextView tvQrStatus;
    private TextView tvPassCodeStatus;
    private TextInputEditText etFirstName, etLastName,etEmail, etPatientId, etDateOfBirth;
    private CheckBox checkboxAccept;
    private Button btnStartSession;
    private TextView formTitleTextView;
    private ProgressBar progressBarSearch;

    private SessionViewModel viewModel;
    private NavController navController;
    private CardItem selectedCard;

    private boolean isQrScanned = false;
    private String encryptedQrData = null;
    private ActivityResultLauncher<Intent> qrScanLauncher;
    private SearchRepository searchRepository;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(SessionViewModel.class);
        registerQrScanResultHandler();

        searchRepository = SearchRepository.getInstance();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_form, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        navController = NavHostFragment.findNavController(this);
        initViews(view);
        setupListeners();
        updateStartSessionButtonState();

        selectedCard = viewModel.selectedCard.getValue();
        if (selectedCard == null) {
            Log.e(TAG, "Error: Selected CardItem is null in arguments.");
            Toast.makeText(getContext(), "Error: Session data missing.", Toast.LENGTH_LONG).show();
            requireActivity().finish();
        } else {
            Log.d(TAG, "Received CardItem: " + selectedCard.getTitle() + ", Type: " + selectedCard.getType());
        }

        if (formTitleTextView != null) {
            formTitleTextView.setText(selectedCard.getTitle());
            Log.d(TAG, "Setting fragment title to: " + selectedCard.getTitle());
        } else {
            Log.w(TAG, "Could not set fragment title - Card or TextView is null.");
            if (formTitleTextView != null) formTitleTextView.setText("");
        }
    }

    private void registerQrScanResultHandler() {
        qrScanLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == AppCompatActivity.RESULT_OK && result.getData() != null) {
                        encryptedQrData = result.getData().getStringExtra("ENCRYPTED_DATA");
                        if (encryptedQrData != null && !encryptedQrData.isEmpty()) {
                            isQrScanned = true;
                            tvQrStatus.setText("✓ QR code scanned successfully");
                            tvQrStatus.setVisibility(View.VISIBLE);
                            updateStartSessionButtonState();
                        } else {
                            Toast.makeText(requireContext(), "Failed to get data from QR code", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(requireContext(), "QR scan cancelled or failed", Toast.LENGTH_SHORT).show();
                    }
                }
        );
    }

    private void initViews(View view) {
        formTitleTextView = view.findViewById(R.id.formTitleTextView);

        radioGroup = view.findViewById(R.id.radioGroup);
        radioQrCode = view.findViewById(R.id.radioQrCode);
        radioManual = view.findViewById(R.id.radioManual);

        layoutQrCode = view.findViewById(R.id.layoutQrCode);
        layoutManual = view.findViewById(R.id.layoutManual);

        etPasscode = view.findViewById(R.id.etPasscode);
        btnScanQr = view.findViewById(R.id.btnScanQr);
        tvQrStatus = view.findViewById(R.id.tvQrStatus);
        tvPassCodeStatus = view.findViewById(R.id.tvPassCodeStatus);

        etFirstName = view.findViewById(R.id.etFirstName);
        etLastName = view.findViewById(R.id.etLastName);
        etEmail = view.findViewById(R.id.etEmail);
        etDateOfBirth = view.findViewById(R.id.etDateOfBirth);
        etPatientId = view.findViewById(R.id.etPatientId);
        checkboxAccept = view.findViewById(R.id.checkboxAccept);

        btnStartSession = view.findViewById(R.id.btnStartSession);
        etDateOfBirth.addTextChangedListener(new DateInputMask(etDateOfBirth));

        progressBarSearch = view.findViewById(R.id.progressBarSearch);
    }

    private void setupListeners() {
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
            updateStartSessionButtonState();
        });

        progressBarSearch.setVisibility(View.GONE);
        btnScanQr.setOnClickListener(v -> launchQrScanner());

        TextWatcher formWatcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { updateStartSessionButtonState(); }
        };

        etPasscode.addTextChangedListener(formWatcher);
        etFirstName.addTextChangedListener(formWatcher);
        etLastName.addTextChangedListener(formWatcher);
        etEmail.addTextChangedListener(formWatcher);
        etPatientId.addTextChangedListener(formWatcher);

        etDateOfBirth.addTextChangedListener(formWatcher);
        etDateOfBirth.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                String currentText = etDateOfBirth.getText().toString().trim();
                if (currentText.isEmpty()) {
                    etDateOfBirth.setText("DD/MM/YYYY");
                    etDateOfBirth.setSelection(0);
                }
            }
        });

        checkboxAccept.setOnCheckedChangeListener((v, i) -> updateStartSessionButtonState());

        btnStartSession.setOnClickListener(v -> {
            if (isFormInputValid()) {
                if (radioQrCode.isChecked()) {
                    String passcode = etPasscode.getText().toString().trim();
                    decryptAndProceed(encryptedQrData, passcode);
                } else {
                    performManualSearchAndProceed();
                }
            } else {
                Toast.makeText(requireContext(), "Please complete all required fields correctly", Toast.LENGTH_SHORT).show();
            }
        });
    }


    private void performManualSearchAndProceed() {
        // Get data from fields
        final String firstName = Objects.requireNonNull(etFirstName.getText()).toString().trim();
        final String lastName = Objects.requireNonNull(etLastName.getText()).toString().trim();
        final String email = Objects.requireNonNull(etEmail.getText()).toString().trim();
        final String patientId = Objects.requireNonNull(etPatientId.getText()).toString().trim();
        final String dateOfBirth = Objects.requireNonNull(etDateOfBirth.getText()).toString().trim();

        progressBarSearch.setVisibility(View.VISIBLE);
        btnStartSession.setEnabled(false);

        searchRepository.performProfileSearch(patientId, new SearchRepository.ProfileSearchCallback() {
            @Override
            public void onProfilesFound(List<Profile> profiles) {
                if (!isAdded() || getActivity() == null) return;

                getActivity().runOnUiThread(() -> {
                    progressBarSearch.setVisibility(View.GONE);

                    Log.d(TAG, "Profile search completed. Profiles found: " + profiles.size());

                    if (profiles.isEmpty()) {
                        showProceedWithoutProfileDialog(firstName, lastName, email, patientId, dateOfBirth);
                    } else if (profiles.size() == 1) {
                        Profile foundProfile = profiles.get(0);
                        if (foundProfile.getId().equals(patientId) && foundProfile.getDateOfBirth().equals(dateOfBirth)) {
                            Log.i(TAG, "Manual entry matches existing profile for ID: " + patientId);
                            String patientData = foundProfile.toStringSession(); // Use existing profile data
                            proceedWithManualData(patientData);
                        } else {
                            Log.w(TAG, "Profile found for ID " + patientId + ", but DOB does not match.");
                            Toast.makeText(requireContext(), R.string.profile_found_dob_mismatch, Toast.LENGTH_LONG).show();
                            btnStartSession.setEnabled(true); // Re-enable button to allow correction/retry
                        }
                    }
                     else {
                        // This case should not happen based on requirements (unique IDs in israel)
                        // but in testing it does, we will consider this the no results case.
                        showProceedWithoutProfileDialog(firstName, lastName, email, patientId, dateOfBirth);
                    }
                });
            }

            @Override
            public void onError(String error) {
                if (!isAdded() || getActivity() == null) return;

                getActivity().runOnUiThread(() -> {
                    progressBarSearch.setVisibility(View.GONE);
                    btnStartSession.setEnabled(true);
                    Log.e(TAG, "Profile search error: " + error);
                    Toast.makeText(requireContext(), getString(R.string.search_error_profiles, error), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void showProceedWithoutProfileDialog(String firstName, String lastName, String email, String patientId, String dateOfBirth) {
        if (!isAdded() || getContext() == null) return;

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_no_profile_title)
                .setMessage(R.string.dialog_no_profile_message)
                .setPositiveButton(R.string.dialog_proceed_button, (dialog, which) -> {
                    Log.i(TAG, "Proceeding without matching profile for ID: " + patientId);
                    String manualPatientData = "{" +
                            "id: " + patientId + ", " +
                            "name: " + firstName + " " +lastName + ", " +
                            "email: " + email + ", " +
                            "date_of_birth: " + dateOfBirth + "}";
                    proceedWithManualData(manualPatientData);
                })
                .setNegativeButton(R.string.dialog_cancel_button, (dialog, which) -> {
                    Log.d(TAG, "User cancelled proceeding without profile.");
                    btnStartSession.setEnabled(true);
                    dialog.dismiss();
                })
                .setCancelable(false)
                .show();
    }


    private void launchQrScanner() {
        Intent intent = new Intent(requireContext(), ScanQRActivity.class);
        qrScanLauncher.launch(intent);
    }

    private void decryptAndProceed(String encryptedData, String passcode) {
        Calendar calendar = Calendar.getInstance();
        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH) + 1; // Months are zero-based
        int day = calendar.get(Calendar.DAY_OF_MONTH);
        String currentDate = day + "/" + month + "/" + year;

        try {
            String decryptedData = AESUtil.decrypt(encryptedData, passcode);
            List<String> data = Arrays.asList(decryptedData.split(","));
            if (data.get(data.size()-1) == null || !Objects.equals(data.get(data.size() - 1), currentDate)) {
                throw new Exception("Decrypted data is empty, invalid, or expired.");
            }
            String patientData = "{" +
                    "id: " + data.get(0) + ", " +
                    "name: " + data.get(1) + ", " +
                    "email: " + data.get(2) + ", " +
                    "date_of_birth: " + data.get(3) + "}";

            viewModel.setPatientData(patientData);
            navigateToNextStep();
        } catch (Exception e) {
            Log.e(TAG, "Decryption failed", e);
            tvPassCodeStatus.setText("✗ PIN and QR code don't match");
            tvPassCodeStatus.setVisibility(View.VISIBLE);
            Toast.makeText(requireContext(), "Decryption failed. Invalid passcode or QR code.", Toast.LENGTH_LONG).show();
        }
    }

    private void proceedWithManualData(String patientData) {
        viewModel.setPatientData(patientData);
        navigateToNextStep();
    }

    private void navigateToNextStep() {
        if (selectedCard == null || selectedCard.getType() == null) {
            Log.e(TAG, "Cannot navigate, session type is unknown.");
            Toast.makeText(requireContext(),"Error: Unknown session type.", Toast.LENGTH_SHORT).show();
            return;
        }

        int actionId;
        switch (selectedCard.getType()) {
            case "Default Audio":
                actionId = R.id.action_formFragment_to_audioRecordFragment;
                break;
                // NOTE: here we add new sessions.
//            case "VR":
//                actionId = R.id.action_formFragment_to_vrRecordFragment;
//                break;
//            case "Relaxation":
//                actionId = R.id.action_formFragment_to_relaxationFragment;
//                break;
            default:
                Log.e(TAG, "Unsupported session type for navigation: " + selectedCard.getType());
                Toast.makeText(requireContext(),"Error: Session type not supported.", Toast.LENGTH_SHORT).show();
                return;
        }

        Log.d(TAG, "Navigating to next step with action ID: " + actionId);
        navController.navigate(actionId);
    }


    private void updateStartSessionButtonState() {
        btnStartSession.setEnabled(isFormInputValid());
    }

    private boolean isFormInputValid() {
        if (!radioQrCode.isChecked() && !radioManual.isChecked()) return false;

        if (radioQrCode.isChecked()) {
            return isQrScanned && etPasscode.getText() != null && etPasscode.getText().toString().trim().length() == 6;
        } else {
            // TODO: Add more robust validation (e.g., date format, patient ID length)
            boolean namesValid = etFirstName.getText() != null && !etFirstName.getText().toString().trim().isEmpty() &&
                    etLastName.getText() != null && !etLastName.getText().toString().trim().isEmpty();
            boolean dobValid = etDateOfBirth.getText() != null && etDateOfBirth.getText().toString().matches("\\d{2}/\\d{2}/\\d{4}");
            boolean idValid = etPatientId.getText() != null && etPatientId.getText().toString().trim().length() == 9;

            return namesValid && dobValid && idValid && checkboxAccept.isChecked();
        }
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
}