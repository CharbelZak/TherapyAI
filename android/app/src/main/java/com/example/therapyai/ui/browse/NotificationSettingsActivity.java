package com.example.therapyai.ui.browse;

import androidx.appcompat.app.AppCompatActivity;
import android.os.Bundle;
import android.widget.Button;

import com.example.therapyai.R;
import com.example.therapyai.data.local.LocalStorageManager;
import com.example.therapyai.util.DialogUtils;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class NotificationSettingsActivity extends AppCompatActivity {

    private SwitchMaterial switchVibration;
    private SwitchMaterial switchSound;
    private SwitchMaterial switchPopup;
    private Button buttonOpenSystemSettings;
    private LocalStorageManager localStorageManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification_settings);

        localStorageManager = LocalStorageManager.getInstance();

        // Find views
        switchVibration = findViewById(R.id.switch_vibration);
        switchSound = findViewById(R.id.switch_sound);
        switchPopup = findViewById(R.id.switch_popup);
        buttonOpenSystemSettings = findViewById(R.id.button_open_system_settings);

        // Load initial settings
        loadSettings();

        // Setup listeners
        setupListeners();
    }

    private void loadSettings() {
        switchVibration.setChecked(localStorageManager.isNotificationVibrationEnabled());
        switchSound.setChecked(localStorageManager.isNotificationSoundEnabled());
        switchPopup.setChecked(localStorageManager.isNotificationPopupEnabled());
    }

    private void setupListeners() {
        switchVibration.setOnCheckedChangeListener((buttonView, isChecked) -> {
            localStorageManager.setNotificationVibrationEnabled(isChecked);
        });

        switchSound.setOnCheckedChangeListener((buttonView, isChecked) -> {
            localStorageManager.setNotificationSoundEnabled(isChecked);
        });

        switchPopup.setOnCheckedChangeListener((buttonView, isChecked) -> {
            localStorageManager.setNotificationPopupEnabled(isChecked);
        });

        buttonOpenSystemSettings.setOnClickListener(v -> {
            DialogUtils.openNotificationSettings(this);
        });
    }

    // Handle back button in action bar
    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }
}