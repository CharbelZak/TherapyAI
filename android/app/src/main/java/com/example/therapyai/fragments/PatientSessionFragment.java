package com.example.therapyai.fragments;


import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.therapyai.R;

public class PatientSessionFragment extends Fragment {

    private CheckBox consentCheckBox;
    private Button acceptSessionButton;
    private ImageView qrCodeImageView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_patient_session, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        consentCheckBox = view.findViewById(R.id.consentCheckBox);
        acceptSessionButton = view.findViewById(R.id.acceptSessionButton);
        qrCodeImageView = view.findViewById(R.id.qrCodeImageView);

        acceptSessionButton.setOnClickListener(v -> {
            if (!consentCheckBox.isChecked()) {
                Toast.makeText(getContext(), "Please accept the terms first.",
                               Toast.LENGTH_SHORT).show();
                return;
            }
            // Show the QR code
            qrCodeImageView.setVisibility(View.VISIBLE);

            // Possibly generate a dynamic QR code with relevant data
            // e.g. set an image resource or load from a library
        });
    }
}
