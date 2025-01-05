package com.example.therapyai.ui.fragments.therapist;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.therapyai.ui.sessions.FormActivity;
import com.example.therapyai.ui.sessions.ManageSessionsActivity;
import com.example.therapyai.ui.sessions.ScanQRActivity;
import com.example.therapyai.ui.sessions.SessionActivity;
import com.example.therapyai.R;

public class TherapistSessionFragment extends Fragment {

    private Button createSessionButton, manageSessionsButton,
            openScannerButton, defaultButton;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, 
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_therapist_session, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        createSessionButton = view.findViewById(R.id.createSessionButton);
        manageSessionsButton = view.findViewById(R.id.manageSessionsButton);
        openScannerButton = view.findViewById(R.id.openScannerButton);
        defaultButton = view.findViewById(R.id.defaultButton);
        openScannerButton.setOnClickListener(v -> {
            // Start the scanning activity
            Intent intent = new Intent(getActivity(), ScanQRActivity.class);
            startActivity(intent);
        });

        createSessionButton.setOnClickListener(v -> {
            // For instance, open a "Create Session" screen or a list of session types
            // If a user picks a session, we open session_activity
            Intent intent = new Intent(getActivity(), SessionActivity.class);
            startActivity(intent);
        });

        manageSessionsButton.setOnClickListener(v -> {
            // Launch ManageSessionsActivity
            Intent intent = new Intent(getActivity(), ManageSessionsActivity.class);
            startActivity(intent);
        });

        defaultButton.setOnClickListener(v -> {
            // Open a default activity
            Intent intent = new Intent(getActivity(), FormActivity.class);
            startActivity(intent);
        });
    }
}
