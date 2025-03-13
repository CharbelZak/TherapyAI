package com.example.therapyai.ui.fragments;

import static android.app.UiModeManager.MODE_NIGHT_NO;
import static android.app.UiModeManager.MODE_NIGHT_YES;

import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.therapyai.R;
import com.example.therapyai.data.local.LocalStorageManager;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.ui.browse.AboutActivity;
import com.example.therapyai.ui.browse.AccountActivity;
import com.example.therapyai.ui.browse.InboxActivity;
import com.example.therapyai.ui.browse.SupportActivity;
import com.example.therapyai.ui.browse.ThemeSelectionDialog;
import com.example.therapyai.ui.welcome.WelcomeActivity;

public class BrowseFragment extends Fragment {
    private LocalStorageManager localStorageManager;

    private LinearLayout processOption, accountOption, themeOption, aboutOption;
    private LinearLayout logOutButton, supportOption;
    private TextView themeSubtitleView;

    public BrowseFragment() {
        // Required empty public constructor
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_browse, container, false);

        // Initialize all option views
        initializeViews(view);

        // Set click listeners for all options
        setupClickListeners();

        localStorageManager = LocalStorageManager.getInstance();
        setThemeText(localStorageManager.getThemeMode());

        return view;
    }

    private void initializeViews(View view) {
        processOption = view.findViewById(R.id.processOption);
        accountOption = view.findViewById(R.id.account_option);

        themeOption = view.findViewById(R.id.theme_option);
        themeSubtitleView = view.findViewById(R.id.themeSubtitleView);

        aboutOption = view.findViewById(R.id.aboutOption);
        supportOption = view.findViewById(R.id.supportOption);
        logOutButton = view.findViewById(R.id.logOutButton);
    }

    private void setupClickListeners() {
        // Set up individual click listeners for each option
        processOption.setOnClickListener(v -> navigateToActivity(InboxActivity.class));
        accountOption.setOnClickListener(v -> navigateToActivity(AccountActivity.class));
        aboutOption.setOnClickListener(v -> navigateToActivity(AboutActivity.class));
        supportOption.setOnClickListener(v -> navigateToActivity(SupportActivity.class));

        themeOption.setOnClickListener(this::showThemeMenu);
        logOutButton.setOnClickListener(v -> {
            // Logout the user
            Toast.makeText(getContext(), "Logging out...", Toast.LENGTH_SHORT).show();
            SessionManager.getInstance().logout();

            // move to welcome activity
            Intent welcomeIntent = new Intent(requireContext(), WelcomeActivity.class);
            startActivity(welcomeIntent);
            requireActivity().finish();
        });
    }

    private void showThemeMenu(View view) {
        // Use our custom theme selection dialog instead of PopupMenu
        ThemeSelectionDialog dialog = new ThemeSelectionDialog(requireContext(),
                new ThemeSelectionDialog.ThemeSelectedListener() {
                    @Override
                    public void onThemeSelected(String theme) {
                        applyTheme(theme);
                    }
                });
        dialog.show();
    }

    private void applyTheme(String themeMode) {
        switch (themeMode) {
            case "Light":
                localStorageManager.setApplyTheme(MODE_NIGHT_NO);
                setThemeText(1);
                break;
            case "Dark":
                localStorageManager.setApplyTheme(MODE_NIGHT_YES);
                setThemeText(2);
                break;
            case "System":
            default:
                localStorageManager.setApplyTheme(MODE_NIGHT_FOLLOW_SYSTEM);
                setThemeText(3);
                break;
        }
    }

    private void setThemeText(int themeMode) {
        switch (themeMode) {
            case 1:
                themeSubtitleView.setText("Light");
                break;
            case 2:
                themeSubtitleView.setText("Dark");
                break;
            case 3:
            default:
                themeSubtitleView.setText("System Theme");
                break;
        }
    }

    private void navigateToActivity(Class<?> activityClass) {
        Intent intent = new Intent(getActivity(), activityClass);
        startActivity(intent);
    }
}