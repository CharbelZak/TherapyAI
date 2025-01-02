package com.example.therapyai.sessions;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.therapyai.util.AESUtil;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import javax.crypto.SecretKey;

public class ScanQRActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // If you want a layout with a "scanning..." message or instructions,
        // setContentView(R.layout.activity_scan_qr);
        // or you can skip setting a layout entirely and just start the scan.

        initiateQRScan();
    }

    // maybe use "CaptureActivity" approach from the library.
    private void initiateQRScan() {
//        IntentIntegrator integrator = new IntentIntegrator(this);
//        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
//        integrator.setPrompt("Scan a QR Code");
//        integrator.setCameraId(0);  // Use a specific camera if needed
//        integrator.setOrientationLocked(false);
//        integrator.setBeepEnabled(false);
//        integrator.setBarcodeImageEnabled(false);
//        // Start scanning
//        integrator.initiateScan();


        IntentIntegrator integrator = new IntentIntegrator(this);
        integrator.setCaptureActivity(com.journeyapps.barcodescanner.CaptureActivity.class);
        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
        integrator.setPrompt("Scan the QR code");
        integrator.setOrientationLocked(false);
        integrator.setBeepEnabled(false);
        integrator.initiateScan();
    }

    /**
     * This receives the result from the QR scanning camera.
     */
    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        IntentResult result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
        if (result != null) {
            if (result.getContents() == null) {
                // User pressed back or scanning failed
                Toast.makeText(this, "No QR code found", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                // We have the encrypted data
                String encryptedData = result.getContents();
                // Go to a new Activity to handle passphrase input + decryption
                Intent intent = new Intent(this, QRResultActivity.class);
                intent.putExtra("ENCRYPTED_DATA", encryptedData);
                startActivity(intent);
                finish();
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }
}
