package com.example.therapyai.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.therapyai.R;
import com.example.therapyai.welcome.WelcomeActivity;
import com.example.therapyai.userService.TherapyAIApp;
import com.example.therapyai.userService.UserManager;

// Possibly the same items as therapist but simplified
public class PatientBrowseFragment extends Fragment {
    private UserManager userManager;

    private static final int MODE_NIGHT_YES = 2;
        private static final int MODE_NIGHT_NO = 1;
        private static final int MODE_NIGHT_FOLLOW_SYSTEM = -1;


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
            Button logoutButton = view.findViewById(R.id.logoutButton);
            RadioGroup themeRadioGroup = view.findViewById(R.id.themeRadioGroup);
            RadioButton darkModeRadioButton = view.findViewById(R.id.darkModeRadioButton);
            RadioButton lightModeRadioButton = view.findViewById(R.id.lightModeRadioButton);
            RadioButton systemModeRadioButton = view.findViewById(R.id.systemModeRadioButton);

            userManager = TherapyAIApp.getInstance().getUserManager();

            logoutButton.setOnClickListener(v -> {
                // Logout the user
                Toast.makeText(getContext(), "Logging out...", Toast.LENGTH_SHORT).show();
                userManager.logout();

                // move to welcome activity
                Intent welcomeIntent = new Intent(requireContext(), WelcomeActivity.class);
                startActivity(welcomeIntent);
                requireActivity().finish();
            });


            int savedMode = userManager.getThemeMode();

            // Set the currently selected theme mode in the RadioGroup
            switch (savedMode) {
                case 0: // Dark Mode
                    themeRadioGroup.check(darkModeRadioButton.getId());
                    break;
                case 1: // Light Mode
                    themeRadioGroup.check(lightModeRadioButton.getId());
                    break;
                case 2: // System Default
                default:
                    themeRadioGroup.check(systemModeRadioButton.getId());
                    break;
            }

            themeRadioGroup.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.darkModeRadioButton){
                    userManager.setApplyTheme(MODE_NIGHT_YES);
                }
                else if (checkedId == R.id.lightModeRadioButton){
                    userManager.setApplyTheme(MODE_NIGHT_NO);
                }
                else{
                    userManager.setApplyTheme(MODE_NIGHT_FOLLOW_SYSTEM);

                }
            });

        }

}