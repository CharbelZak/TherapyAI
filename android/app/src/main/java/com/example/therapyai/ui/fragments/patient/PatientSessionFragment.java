package com.example.therapyai.ui.fragments.patient;


import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.LocalStorageManager;


import java.security.SecureRandom;
import java.util.Calendar;
import java.util.Locale;

import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.utils.AESUtil;

import android.view.WindowManager;


public class PatientSessionFragment extends Fragment {
    private Button acceptButton;
    private SessionManager sessionManager;
    private LocalStorageManager localStorageManager;
    private TextView passphraseTextView;

    private static final String ALGORITHM = "AES/CBC/PKCS5Padding";

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.fragment_patient_session, container, false);
        View DialogView = inflater.inflate(R.layout.dialog_qr_code, container, false);
        acceptButton = view.findViewById(R.id.acceptButton);
        passphraseTextView = DialogView.findViewById(R.id.passphraseTextView);

        acceptButton.setOnClickListener(v -> onAcceptClicked());
        localStorageManager = LocalStorageManager.getInstance();
        sessionManager = SessionManager.getInstance();

        // block screen shots
        if (getActivity() != null) {
            getActivity().getWindow().setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE
            );
        }

        return view;
    }

    private void onAcceptClicked() {
        try {
            // Encrypt the message
            String passphrase = generateSixDigitCode();

            Calendar calendar = Calendar.getInstance();
            int year = calendar.get(Calendar.YEAR);
            int month = calendar.get(Calendar.MONTH) + 1; // Months are zero-based
            int day = calendar.get(Calendar.DAY_OF_MONTH);
            String currentDate = day + "/" + month + "/" + year;

            String qrData = sessionManager.getUserId() + ","
                    + sessionManager.getUserEmail() + ","
                    + sessionManager.getUserDateOfBirth() + ","
                    + currentDate;

            String encryptedMessage = AESUtil.encrypt(qrData, passphrase);;

            // Generate QR code (300 x 300 example)
            Bitmap qrBitmap = generateQRCode(encryptedMessage, 300, 300);

            // Show popup with the QR code
            showQRCodePopup(qrBitmap, passphrase);

        } catch (Exception e) {
            e.printStackTrace();
        }

    }

    private Bitmap generateQRCode(String data, int width, int height) {
        com.google.zxing.MultiFormatWriter writer = new com.google.zxing.MultiFormatWriter();
        try {
            com.google.zxing.common.BitMatrix bitMatrix = writer.encode(
                    data,
                    com.google.zxing.BarcodeFormat.QR_CODE,
                    width,
                    height
            );
            com.journeyapps.barcodescanner.BarcodeEncoder encoder = new com.journeyapps.barcodescanner.BarcodeEncoder();
            return encoder.createBitmap(bitMatrix);
        } catch (com.google.zxing.WriterException e) {
            e.printStackTrace();
            return null;
        }
    }

    private void showQRCodePopup(Bitmap qrBitmap, String passphrase) {
        if (getContext() == null) return;

        // Inflate the dialog layout
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        LayoutInflater inflater = getLayoutInflater();
        View dialogView = inflater.inflate(R.layout.dialog_qr_code, null);

        // Find views
        ImageView qrCodeImageView = dialogView.findViewById(R.id.dialog_qrCodeImageView);
        Button closeButton = dialogView.findViewById(R.id.dialog_closeButton);
        TextView passphraseTextView = dialogView.findViewById(R.id.passphraseTextView);

        // Set the QR code + passphrase
        if (qrBitmap != null) {
            qrCodeImageView.setImageBitmap(qrBitmap);
        }
        passphraseTextView.setText("Passphrase: " + passphrase);

        // Set up the dialog
        builder.setView(dialogView);
        AlertDialog dialog = builder.create();

        closeButton.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }


    /**
     * Generates a random 6-digit code, e.g. "374921".
     */
    private String generateSixDigitCode() {
        SecureRandom random = new SecureRandom();
        int num = random.nextInt(1000000); // 0 to 999999
        return String.format(Locale.US, "%06d", num);
    }

}
