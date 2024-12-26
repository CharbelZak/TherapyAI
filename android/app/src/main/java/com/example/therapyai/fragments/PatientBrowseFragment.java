package com.example.therapyai.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.therapyai.MainActivity;
import com.example.therapyai.R;
import com.example.therapyai.SplashActivity;
import com.example.therapyai.WelcomeActivity;
import com.example.therapyai.userService.TherapyAIApp;
import com.example.therapyai.userService.UserManager;

// Possibly the same items as therapist but simplified
public class PatientBrowseFragment extends Fragment {
        private Button logoutButton;
        private UserManager userManager;

        @Nullable
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater,
                                 @Nullable ViewGroup container,
                                 @Nullable Bundle savedInstanceState) {
            return inflater.inflate(R.layout.fragment_patient_browse, container, false);
        }

        @Override
        public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
            super.onViewCreated(view, savedInstanceState);
            logoutButton = view.findViewById(R.id.logoutButton);
            userManager = TherapyAIApp.getInstance().getSessionManager();

            logoutButton.setOnClickListener(v -> {
                // Logout the user
                Toast.makeText(getContext(), "Logging out...", Toast.LENGTH_SHORT).show();
                userManager.logout();

                // move to welcome activity
                Intent welcomeIntent = new Intent(requireContext(), WelcomeActivity.class);
                startActivity(welcomeIntent);
                requireActivity().finish();
            });
        }
}