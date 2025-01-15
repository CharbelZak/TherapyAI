//package com.example.therapyai.ui.fragments.worker;
//
//import android.content.Intent;
//import android.os.Bundle;
//import android.view.LayoutInflater;
//import android.view.View;
//import android.view.ViewGroup;
//import android.widget.Button;
//
//import androidx.annotation.NonNull;
//import androidx.annotation.Nullable;
//import androidx.fragment.app.Fragment;
//
//import com.example.therapyai.R;
//import com.example.therapyai.ui.sessions.ManageSessionsActivity;
//import com.example.therapyai.ui.sessions.ScanQRActivity;
//import com.example.therapyai.ui.sessions.SessionActivity;
//
//public class WorkerSessionFragment extends Fragment {
//
//    private Button createSessionButton, manageSessionsButton;
//    private static final int REQUEST_QR_SCAN = 101;
//    private Button openScannerButton;
//
//    @Nullable
//    @Override
//    public View onCreateView(@NonNull LayoutInflater inflater,
//                             @Nullable ViewGroup container,
//                             @Nullable Bundle savedInstanceState) {
//        View view = inflater.inflate(R.layout.fragment_therapist_session, container, false);
//
//        openScannerButton = view.findViewById(R.id.openScannerButton);
//        openScannerButton.setOnClickListener(v -> {
//            // Start the scanning activity
//            Intent intent = new Intent(getActivity(), ScanQRActivity.class);
//            startActivity(intent);
//        });
//        return view;
//
//    }
//
//    @Override
//    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
//        super.onViewCreated(view, savedInstanceState);
//
//        createSessionButton = view.findViewById(R.id.createSessionButton);
//        manageSessionsButton = view.findViewById(R.id.manageSessionsButton);
//
//        createSessionButton.setOnClickListener(v -> {
//            // For instance, open a "Create Session" screen or a list of session types
//            // If a user picks a session, we open session_activity
//            Intent intent = new Intent(getActivity(), SessionActivity.class);
//            startActivity(intent);
//        });
//
//        manageSessionsButton.setOnClickListener(v -> {
//            // Launch ManageSessionsActivity
//            Intent intent = new Intent(getActivity(), ManageSessionsActivity.class);
//            startActivity(intent);
//        });
//    }
//
////    private void initiateScan() {
////        // Use ZXing IntentIntegrator
////        IntentIntegrator integrator = IntentIntegrator.forSupportFragment(this);
////        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
////        integrator.setPrompt("Scan a QR Code");
////        integrator.setCameraId(0);  // Use a specific camera if needed
////        integrator.setOrientationLocked(false);
////        integrator.setBeepEnabled(false);
////        integrator.setBarcodeImageEnabled(false);
////        // This method starts the scanning UI
////        integrator.initiateScan();
////    }
////
////    // Handle the result from ZXing
////    @Override
////    public void onActivityResult(int requestCode, int resultCode, Intent data) {
////        IntentResult result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
////        if (result != null) {
////            // If result.getContents() is null, scanning was cancelled
////            if (result.getContents() == null) {
////                // No QR code was scanned; stay on this Fragment
////                Toast.makeText(getContext(), "Scan cancelled or no QR code found", Toast.LENGTH_SHORT).show();
////            } else {
////                // We have valid QR code data
////                String scannedData = result.getContents();
////                handleScannedData(scannedData);
////            }
////        } else {
////            super.onActivityResult(requestCode, resultCode, data);
////        }
////    }
////
////    private void handleScannedData(String data) {
////        // In this example, we parse the data.
////        // Suppose the data format is "user123,2024-12-24,abc123XYZ"
////        // This is just an example; adapt to your actual encoding.
////        String[] parts = data.split(",");
////        if (parts.length == 3) {
////            String userId = parts[0];
////            String acceptanceDate = parts[1];
////            String uniqueToken = parts[2];
////
////            // Now proceed to an Activity, passing these details
////            Intent intent = new Intent(getContext(), QRResultActivity.class);
////            intent.putExtra("USER_ID", userId);
////            intent.putExtra("DATE", acceptanceDate);
////            intent.putExtra("TOKEN", uniqueToken);
////            startActivity(intent);
////
////        } else {
////            Toast.makeText(getContext(), "Invalid QR code format", Toast.LENGTH_SHORT).show();
////        }
////    }
//}
