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
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.example.therapyai.R;
import com.example.therapyai.data.local.LocalStorageManager;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.repository.ProcessedDataRepository;
import com.example.therapyai.ui.MainActivity;
import com.example.therapyai.ui.browse.AboutActivity;
import com.example.therapyai.ui.browse.AccountActivity;
import com.example.therapyai.ui.browse.InboxActivity;
import com.example.therapyai.ui.browse.NotificationSettingsActivity;
import com.example.therapyai.ui.browse.SupportActivity;
import com.example.therapyai.ui.browse.ThemeSelectionDialog;
import com.example.therapyai.ui.welcome.WelcomeActivity;
import com.google.android.material.badge.BadgeDrawable;

public class BrowseFragment extends Fragment {
    private LocalStorageManager localStorageManager;

    private LinearLayout inboxOption, accountOption, themeOption, aboutOption, notificationOption;
    private LinearLayout logOutButton, supportOption;
    private TextView themeSubtitleView;
    private TextView inboxBadgeView;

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
        accountOption = view.findViewById(R.id.account_option);
        inboxOption = view.findViewById(R.id.inboxOption);
        inboxBadgeView = view.findViewById(R.id.inboxBadgeView);

        themeOption = view.findViewById(R.id.theme_option);
        themeSubtitleView = view.findViewById(R.id.themeSubtitleView);
        notificationOption = view.findViewById(R.id.notification_option);

        aboutOption = view.findViewById(R.id.aboutOption);
        supportOption = view.findViewById(R.id.supportOption);
        logOutButton = view.findViewById(R.id.logOutButton);
    }

    private void setupClickListeners() {
        inboxOption.setOnClickListener(v -> navigateToActivity(InboxActivity.class));
        accountOption.setOnClickListener(v -> navigateToActivity(AccountActivity.class));
        notificationOption.setOnClickListener(v -> navigateToActivity(NotificationSettingsActivity.class));
        aboutOption.setOnClickListener(v -> navigateToActivity(AboutActivity.class));
        supportOption.setOnClickListener(v -> navigateToActivity(SupportActivity.class));

        themeOption.setOnClickListener(this::showThemeMenu);
        logOutButton.setOnClickListener(v -> {
            Toast.makeText(getContext(), "Logging out...", Toast.LENGTH_SHORT).show();
            SessionManager.getInstance().logout();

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

    @Override
    public void onResume() {
        super.onResume();
        AppCompatActivity activity = (AppCompatActivity) getActivity();
        if (activity != null && activity.getSupportActionBar() != null) {
            activity.getSupportActionBar().setTitle("Browse");
        }
        // Update the badge count when the fragment becomes visible
        updateInboxBadgeCount();
    }

    private void updateInboxBadgeCount() {
        // Observe pending data count
        ProcessedDataRepository.getInstance().getPendingCount().observe(getViewLifecycleOwner(), count -> {
            if (count > 0) {
                inboxBadgeView.setVisibility(View.VISIBLE);
                inboxBadgeView.setText(String.valueOf(count));
            } else {
                inboxBadgeView.setVisibility(View.GONE);
            }
        });
    }
}