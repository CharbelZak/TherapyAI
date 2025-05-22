package com.example.therapyai.ui.sessions.defaultAudio;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.ui.adapters.NoteCardAdapter;
import com.example.therapyai.ui.views.AudioVisualizerView;
import com.example.therapyai.ui.viewmodels.SessionViewModel; // Use SessionViewModel
import com.example.therapyai.util.AESUtil;
// Remove HIPAAKeyManager import if key generation is handled elsewhere (e.g., Activity/ViewModel init)
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AudioRecordFragment extends Fragment {

    private static final String TAG = "AudioRecordFragment"; // Renamed TAG

    // --- Views (matching fragment layout IDs) ---
    private AudioVisualizerView waveView;
    private MaterialButton btnStart, btnPauseResume, btnStop, btnAddNote;
    private RecyclerView rvNotes;
    private TextView timerTextView;
    private View recordingIndicator;
    private TextView recordingStatusText;
    // --- End Views ---

    // --- Adapters & Data ---
    private NoteCardAdapter noteCardAdapter;
    // NoteCards list will now come from ViewModel primarily
    // private ArrayList<NoteCard> noteCards = new ArrayList<>();

    // --- ViewModel & Navigation ---
    private SessionViewModel viewModel;
    private NavController navController;

    // --- Service Binding ---
    private RecordingService recordingService;
    private boolean isBound = false;
    private boolean sessionFinishedOrCancelled = false;

    // --- Permissions ---
    private ActivityResultLauncher<String> requestPermissionLauncher;

    // --- State & UI ---
    private @ColorInt int themedTextColorSecondary;
    private Handler uiUpdateHandler = new Handler(Looper.getMainLooper());
    private Runnable uiUpdateRunnable;
    private static final long UI_UPDATE_INTERVAL = 500; // ms
    private Handler blinkHandler = new Handler(Looper.getMainLooper());
    private Runnable blinkRunnable;
    private ExecutorService executorService = Executors.newSingleThreadExecutor();


    // --- Lifecycle Methods ---

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate");
        viewModel = new ViewModelProvider(requireActivity()).get(SessionViewModel.class);

        // Register permission launcher
        requestPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isGranted -> {
                    if (isGranted) {
                        Log.i(TAG, "RECORD_AUDIO permission granted via launcher.");
                        updateUiBasedOnServiceState(); // Re-check button states etc.
                    } else {
                        Log.w(TAG, "RECORD_AUDIO permission denied via launcher.");
                        Toast.makeText(requireContext(), R.string.toast_permission_denied, Toast.LENGTH_LONG).show();
                        updateUiBasedOnServiceState(); // Update UI (buttons likely disabled)
                    }
                });

        // Handle back press within the fragment ONLY if recording is active
        requireActivity().getOnBackPressedDispatcher().addCallback(this, // Use 'this' for fragment lifecycle
                new OnBackPressedCallback(true) { // Initially enabled
                    @Override
                    public void handleOnBackPressed() {
                        boolean isSessionRunning = isBound && recordingService != null && recordingService.isRecording();
                        if (isSessionRunning) {
                            stopUiUpdates();
                            showCancelConfirmationDialog();
                        } else {
                            // If not recording, disable this callback and let Activity handle it
                            setEnabled(false);
                            requireActivity().onBackPressed(); // Trigger Activity's handler
                        }
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        Log.d(TAG, "onCreateView");
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_audio_record, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Log.d(TAG, "onViewCreated");
        navController = NavHostFragment.findNavController(this); // Get NavController

        initViews(view);
        setupNotesRecyclerView();
        setupButtonListeners();
        loadThemeColors();

        // Start binding to service
        Intent serviceIntent = new Intent(requireContext(), RecordingService.class);
        startAndBindService(serviceIntent);

        // Observe notes from ViewModel
        viewModel.otherNotes.observe(getViewLifecycleOwner(), notes -> {
            Log.d(TAG, "Observed otherNotes update from ViewModel. Count: " + (notes != null ? notes.size() : 0));
            if (notes != null && noteCardAdapter != null) {
                noteCardAdapter.updateNotes(new ArrayList<>(notes)); // Update adapter
            }
        });

        checkAudioPermission(); // Check permission after view is created
    }

    @Override
    public void onResume() {
        super.onResume();
        Log.d(TAG, "onResume");
        updateUiBasedOnServiceState();
        startUiUpdates(); // Restart UI polling
    }

    @Override
    public void onPause() {
        super.onPause();
        Log.d(TAG, "onPause");
        stopUiUpdates(); // Stop polling when not visible
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        Log.d(TAG, "onDestroyView");
        stopUiUpdates(); // Stop polling
        blinkHandler.removeCallbacksAndMessages(null); // Stop blinking

        // --- Unbind Service ---
        if (isBound && recordingService != null) {
            recordingService.setAmplitudeListener(null); // Remove listener
            try {
                requireActivity().unbindService(serviceConnection);
                Log.d(TAG, "Unbound service in onDestroyView.");
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Error unbinding service in onDestroyView: " + e.getMessage());
            }
        }
        isBound = false;
        recordingService = null; // Release service reference

        // Release View references (optional but good practice for fragments)
        waveView = null;
        btnStart = null; // etc. for all views
        rvNotes = null;
        timerTextView = null;
        recordingIndicator = null;
        recordingStatusText = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy");
        // Shutdown executor only when fragment is fully destroyed
        if (!executorService.isShutdown()) {
            executorService.shutdown();
        }
    }

    // --- Initialization and Setup ---

    private void initViews(View view) {
        // Use view.findViewById
        waveView = view.findViewById(R.id.waveView_frag);
        btnStart = view.findViewById(R.id.btnStart_frag);
        btnPauseResume = view.findViewById(R.id.btnPauseResume_frag);
        btnStop = view.findViewById(R.id.btnStop_frag);
        btnAddNote = view.findViewById(R.id.btnAddNote_frag);
        timerTextView = view.findViewById(R.id.timerTextView_frag);
        recordingIndicator = view.findViewById(R.id.recordingIndicator_frag);
        recordingStatusText = view.findViewById(R.id.recordingStatusText_frag);
        rvNotes = view.findViewById(R.id.rvNotes_frag);
    }

    private void setupNotesRecyclerView() {
        // Initialize with empty list; ViewModel observer will populate it
        noteCardAdapter = new NoteCardAdapter(new ArrayList<>(), this::showEditNoteDialog);
        rvNotes.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvNotes.setAdapter(noteCardAdapter);
    }

    private void loadThemeColors() {
        TypedValue typedValue = new TypedValue();
        Resources.Theme theme = requireContext().getTheme();
        if (!theme.resolveAttribute(android.R.attr.textColorSecondary, typedValue, true)) {
            theme.resolveAttribute(R.attr.colorOnPrimaryBackground, typedValue, true);
        }
        themedTextColorSecondary = typedValue.data;
    }

    private void setupButtonListeners() {
        // Reuse logic from Activity
        btnStart.setOnClickListener(v -> attemptStartRecording());
        btnPauseResume.setOnClickListener(v -> togglePauseResume());
        btnStop.setOnClickListener(v -> confirmStopRecording());
        btnAddNote.setOnClickListener(v -> showAddNoteDialog());
    }

    // --- Service Binding & Communication ---

    private void startAndBindService(Intent serviceIntent) {
        try {
            // Attempt to bind
            boolean didBind = requireActivity().bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE);
            if (!didBind) {
                handleServiceBindingError("bindService returned false.");
            } else {
                Log.d(TAG, "Successfully requested service bind.");
            }
        } catch (Exception e) {
            handleServiceBindingError("Exception during bindService: " + e.getMessage());
        }
    }

    private void handleServiceBindingError(String message) {
        Log.e(TAG, "Service Binding Error: " + message);
        Toast.makeText(requireContext(), "Error connecting to recording service.", Toast.LENGTH_LONG).show();
        // Consider navigating back or disabling functionality
        // Optionally: navController.popBackStack();
    }

    private ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            if (isDetached() || getContext() == null) { // Check if fragment is still valid
                Log.w(TAG, "onServiceConnected called but fragment is detached or context is null.");
                return;
            }
            Log.i(TAG, "RecordingService connected");
            RecordingService.LocalBinder binder = (RecordingService.LocalBinder) iBinder;
            recordingService = binder.getService();
            isBound = true;

            recordingService.setAmplitudeListener(amplitude -> {
                // Ensure view is still available before updating
                if (waveView != null && getActivity() != null) {
                    getActivity().runOnUiThread(() -> {
                        if (waveView != null) waveView.updateAmplitude(amplitude);
                    });
                }
            });

            updateUiBasedOnServiceState();
            startUiUpdates();
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            if (isDetached() || getContext() == null) {
                Log.w(TAG, "onServiceDisconnected called but fragment is detached or context is null.");
                return;
            }
            Log.w(TAG, "RecordingService disconnected unexpectedly!");
            Toast.makeText(requireContext(), R.string.toast_service_disconnected, Toast.LENGTH_LONG).show();

            // --- Graceful handling of disconnection ---
            // Attempt to retrieve the file path if available and possible
            String lastKnownPath = (recordingService != null && recordingService.getEncryptedRecordingFile() != null) ?
                    recordingService.getEncryptedRecordingFile().getAbsolutePath() : null;

            isBound = false;
            recordingService = null;
            stopUiUpdates();
            updateUiBasedOnServiceState(); // Update UI to reflect stopped state

            // If a file path was obtained, try to proceed to summary/review
            if (lastKnownPath != null && new File(lastKnownPath).exists()) {
                Log.w(TAG, "Service disconnected, but found an encrypted recording file. Proceeding.");
                viewModel.setEncryptedAudioFilePath(lastKnownPath);
                navigateToNextStep();
            } else {
                Log.e(TAG, "Service disconnected, no valid recording file found. Cannot proceed.");
                showErrorDialog(getString(R.string.dialog_title_error), getString(R.string.error_recording_interrupted));
            }
        }
    };

    // --- UI Update Logic ---

    private void startUiUpdates() {
        // Reuse logic from Activity
        stopUiUpdates(); // Ensure no double runs
        if (!isBound || recordingService == null || uiUpdateRunnable != null) return; // Check state
        Log.d(TAG, "Starting UI update polling.");
        uiUpdateRunnable = new Runnable() {
            @Override
            public void run() {
                // Check if still bound and service exists before accessing
                if (isBound && recordingService != null && getView() != null) {
                    updateUiBasedOnServiceState();
                    // Only continue polling if actively recording and not paused
                    if (recordingService.isRecording() && !recordingService.isPaused()) {
                        uiUpdateHandler.postDelayed(this, UI_UPDATE_INTERVAL);
                    } else {
                        stopUiUpdates(); // Stop if paused or stopped
                    }
                } else {
                    stopUiUpdates(); // Stop if unbound or view destroyed
                }
            }
        };
        uiUpdateHandler.post(uiUpdateRunnable); // Start the first update
    }

    private void stopUiUpdates() {
        // Reuse logic from Activity
        if (uiUpdateRunnable != null) {
            Log.d(TAG, "Stopping UI update polling.");
            uiUpdateHandler.removeCallbacks(uiUpdateRunnable);
            uiUpdateRunnable = null;
        }
    }

    private void updateUiBasedOnServiceState() {
        if (viewModel == null || !isAdded()) {
            Log.w(TAG,"updateUiBasedOnServiceState: View not available or fragment not added.");
            return;
        }

        // Reuse logic from Activity, ensuring view references are checked for null
        boolean serviceBound = isBound && recordingService != null;
        boolean sessionRunning = serviceBound && recordingService.isRecording();
        boolean sessionPaused = serviceBound && recordingService.isPaused();
        long currentElapsedTime = serviceBound ? recordingService.getElapsedTimeMillis() : 0;
        boolean hasPermission = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;

        if (timerTextView != null) timerTextView.setText(formatElapsedTime(currentElapsedTime));

        // Visibility and Enabling logic (check views for null)
        if (btnStart != null) {
            btnStart.setVisibility(sessionRunning ? View.GONE : View.VISIBLE);
            btnStart.setEnabled(!sessionRunning && serviceBound && hasPermission);
        }
        if (btnPauseResume != null) {
            btnPauseResume.setVisibility(sessionRunning ? View.VISIBLE : View.GONE);
            btnPauseResume.setEnabled(sessionRunning);
        }
        if (btnStop != null) {
            btnStop.setVisibility(sessionRunning ? View.VISIBLE : View.GONE);
            btnStop.setEnabled(sessionRunning);
        }
        if (btnAddNote != null) btnAddNote.setEnabled(sessionRunning);

        // Pause/Resume styling
        if (sessionRunning && btnPauseResume != null) {
            if (sessionPaused) {
                btnPauseResume.setText(R.string.button_resume);
                btnPauseResume.setIconResource(R.drawable.ic_play);
                btnPauseResume.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.custom_resume_green)));
                int onPrimaryColor = ContextCompat.getColor(requireContext(), R.color.on_custom_resume_green);
                btnPauseResume.setTextColor(onPrimaryColor);
                btnPauseResume.setIconTint(ColorStateList.valueOf(onPrimaryColor));
                pauseRecordingIndicator();
            } else {
                btnPauseResume.setText(R.string.button_pause);
                btnPauseResume.setIconResource(R.drawable.baseline_paused_24);
                btnPauseResume.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.orange)));
                int onOrangeColor = ContextCompat.getColor(requireContext(), R.color.black);
                btnPauseResume.setTextColor(onOrangeColor);
                btnPauseResume.setIconTint(ColorStateList.valueOf(onOrangeColor));
                resumeRecordingIndicator();
            }
        } else {
            // Reset UI elements if not running
            stopRecordingIndicator();
            if(waveView != null) waveView.resetWaveform();
            if (timerTextView != null && currentElapsedTime == 0) timerTextView.setText(formatElapsedTime(0));
            if (btnPauseResume != null) { // Reset Pause/Resume button appearance
                btnPauseResume.setText(R.string.button_pause);
                btnPauseResume.setIconResource(R.drawable.baseline_paused_24);
                // Reset background/text/icon tint to default or another state
                // btnPauseResume.setBackgroundTintList( ... default color ... );
            }
        }

        // Status Text
        if (recordingStatusText != null) {
            if (!serviceBound) {
                recordingStatusText.setText(R.string.status_service_connecting);
                recordingStatusText.setTextColor(themedTextColorSecondary);
            } else if (!sessionRunning) {
                recordingStatusText.setText(R.string.status_ready_to_record);
                recordingStatusText.setTextColor(themedTextColorSecondary);
            }
            // Recording/Paused status is handled by indicator methods
        }
    }


    // --- Recording Control Logic ---

    private void attemptStartRecording() {
        // Reuse logic from Activity, using requireContext()
        if (!isBound || recordingService == null) {
            Toast.makeText(requireContext(), R.string.toast_service_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        if (recordingService.isRecording()) {
            Log.w(TAG, "Start attempt ignored: Service is already recording.");
            return;
        }
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            showConsentDialog();
        } else {
            checkAudioPermission(); // Request if not granted
        }
    }

    private void startActualRecording() {
        if (!isBound || recordingService == null) {
            Log.e(TAG, "Cannot start recording, service not bound.");
            Toast.makeText(requireContext(), R.string.toast_recording_start_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            viewModel.clearSensitiveSessionData(); // Clear old paths/DEKs before starting new
            recordingService.startRecording();
            sessionFinishedOrCancelled = false;
            updateUiBasedOnServiceState();
            startUiUpdates();
            Log.i(TAG, "Start recording command sent to service.");
        } catch (SecurityException se) {
            Log.e(TAG, "Security error starting recording (likely user auth needed for Keystore key)", se);
            // This will be caught if HIPAAKeyManager.getOrCreateKey() in service throws UserNotAuthenticatedException
            viewModel.requestUserAuthentication(SessionViewModel.AuthReason.START_RECORDING);
            updateUiBasedOnServiceState();
        } catch (IOException e) {
            Log.e(TAG, "Error starting recording via service", e);
            Toast.makeText(requireContext(), getString(R.string.toast_recording_start_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
            viewModel.postErrorMessage(getString(R.string.toast_recording_start_failed) + ": " + e.getMessage());
            updateUiBasedOnServiceState();
        }
    }

    private void togglePauseResume() {
        // Reuse logic from Activity
        if (!isBound || recordingService == null || !recordingService.isRecording()) return;
        if (recordingService.isPaused()) {
            recordingService.resumeRecording();
        } else {
            recordingService.pauseRecording();
        }
        updateUiBasedOnServiceState(); // Force UI update immediately
    }

    private void confirmStopRecording() {
        // Reuse logic from Activity
        if (!isBound || recordingService == null || !recordingService.isRecording()) return;
        stopUiUpdates(); // Stop polling while dialog is shown
        showStopConfirmationDialog();
    }


    private void stopActualRecordingAndProceed() {
        if (!isBound || recordingService == null) {
            Log.e(TAG,"Cannot stop recording, service not bound.");
            viewModel.postErrorMessage(getString(R.string.error_service_unavailable_stop));
            startUiUpdates();
            return;
        }

        File encAudioFile = recordingService.getEncryptedRecordingFile();
        String encryptedDekBase64 = recordingService.getEncryptedDEK_Base64(); // Get the encrypted DEK
        long finalElapsedTime = recordingService.getElapsedTimeMillis();

        recordingService.stopRecordingAndForeground();
        sessionFinishedOrCancelled = true;

        if (timerTextView != null) timerTextView.setText(formatElapsedTime(finalElapsedTime));
        updateUiBasedOnServiceState();

        // Check both audio file and encrypted DEK
        if (encAudioFile != null && encAudioFile.exists() && encAudioFile.length() > (AESUtil.GCM_IV_LENGTH + 100) &&
                encryptedDekBase64 != null && !encryptedDekBase64.isEmpty()) {
            Log.i(TAG,"Recording stopped. Encrypted audio file and DEK available.");
            viewModel.setEncryptedAudioFilePath(encAudioFile.getAbsolutePath());
            viewModel.setEncryptedDataEncryptionKey(encryptedDekBase64); // Store encrypted DEK in ViewModel
            navigateToNextStep();
        } else {
            Log.e(TAG, "Stop recording: Missing valid ENCRYPTED audio file or ENCRYPTED DEK.");
            if (encAudioFile == null || !encAudioFile.exists() || encAudioFile.length() <= (AESUtil.GCM_IV_LENGTH +100)) {
                Log.e(TAG, "Audio file issue. Path: " + (encAudioFile != null ? encAudioFile.getAbsolutePath() : "null"));
            }
            if (encryptedDekBase64 == null || encryptedDekBase64.isEmpty()){
                Log.e(TAG, "Encrypted DEK is missing.");
            }
            viewModel.postErrorMessage(getString(R.string.error_no_audio_file_or_key)); // Update error message
            viewModel.clearSensitiveSessionData(); // Clear any partial data
        }
    }


    // --- Permissions ---

    private void checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG,"Requesting RECORD_AUDIO permission.");
            // Use the ActivityResultLauncher registered in onCreate
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        } else {
            Log.d(TAG,"RECORD_AUDIO permission already granted.");
            updateUiBasedOnServiceState();
        }
    }
    // onRequestPermissionsResult is handled by the ActivityResultLauncher now

    // --- Dialogs ---

    private void showConsentDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_title_consent)
                .setMessage(R.string.dialog_message_consent)
                .setPositiveButton(R.string.button_begin_recording, (dialogInterface, which) -> {
                    startActualRecording();
                })
                .setNegativeButton(R.string.button_cancel, null)
                .setCancelable(false)
                .show();
    }
    private void showStopConfirmationDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_title_finish_session)
                .setMessage(R.string.dialog_message_finish_session)
                .setPositiveButton(R.string.button_yes_finish, (dialog, which) -> {
                    stopActualRecordingAndProceed();
                })
                .setNegativeButton(R.string.button_no_cancel, (dialog, which) -> {
                    startUiUpdates(); // Resume polling
                })
                .setOnCancelListener(dialog -> startUiUpdates())
                .show();
    }
    private void showCancelConfirmationDialog(){
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_title_cancel_recording)
                .setMessage(R.string.dialog_message_cancel_recording)
                .setPositiveButton(R.string.button_yes_cancel, (dialog, which) -> {
                    cancelRecordingAndCleanup();
                    // Navigate back after cleanup
                    // navController.popBackStack(); // Go back one step in nav graph
                    // OR finish the host activity if appropriate
                    requireActivity().finish();
                })
                .setNegativeButton(R.string.button_no_keep_recording, (dialog, which) -> {
                    startUiUpdates(); // Resume polling
                })
                .setOnCancelListener(dialog -> startUiUpdates()) // Resume polling if dismissed
                .show();
    }
    private void showErrorDialog(String title, String message) {
        if (getActivity() != null && !getActivity().isFinishing()) {
            new AlertDialog.Builder(requireContext())
                    .setTitle(title)
                    .setMessage(message)
                    .setPositiveButton(R.string.button_ok, null)
                    .show();
        }
    }

    // --- Note Handling (Interacts with ViewModel) ---

    private void showAddNoteDialog() {
        // Reuse logic from Activity, but save to ViewModel
        if (!isBound || recordingService == null || !recordingService.isRecording()) {
            viewModel.postErrorMessage("Cannot add note - no active recording session.");
            return;
        }

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        CheckBox cbTimestamp = dialogView.findViewById(R.id.cbTimestamp);
        cbTimestamp.setChecked(!recordingService.isPaused());

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_title_add_note)
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                        String title;
                        String timestampStr = "";
                        if (cbTimestamp.isChecked()) {
                            long currentElapsedMillis = recordingService.getElapsedTimeMillis();
                            timestampStr = formatElapsedTime(currentElapsedMillis);
                            title = getString(R.string.note_title_timestamped, timestampStr);
                        } else {
                            // Get next index based on ViewModel's list size
                            int nextIndex = viewModel.otherNotes.getValue() != null ? viewModel.otherNotes.getValue().size() : 0;
                            title = getString(R.string.note_title_generic, nextIndex + 1); // Use VM list size
                        }
                        // Create NoteCard (index might be assigned by VM or use size)
                        NoteCard newNote = new NoteCard(title, timestampStr, noteText, -1); // Let VM assign final index
                        viewModel.saveOtherNote(newNote); // <-- SAVE NOTE TO VIEWMODEL
                        // RecyclerView updates via ViewModel observer
                        // rvNotes.scrollToPosition(noteCardAdapter.getItemCount() - 1); // Scroll if needed
                    }
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    private void showEditNoteDialog(NoteCard noteCardToEdit) {
        // Reuse logic from Activity, but save/delete via ViewModel
        if (noteCardToEdit == null) return;

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_note, null);
        EditText etNote = dialogView.findViewById(R.id.etNote);
        dialogView.findViewById(R.id.cbTimestamp).setVisibility(View.GONE);
        etNote.setText(noteCardToEdit.getContent());

        new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.dialog_title_edit_note) + " (" + noteCardToEdit.getTitle() + ")")
                .setView(dialogView)
                .setPositiveButton(R.string.button_save, (dialogInterface, i) -> {
                    String updatedNoteText = etNote.getText().toString().trim();
                    if (!updatedNoteText.equals(noteCardToEdit.getContent())) { // Check if changed
                        noteCardToEdit.setContent(updatedNoteText);
                        viewModel.saveOtherNote(noteCardToEdit); // <-- UPDATE NOTE IN VIEWMODEL
                    }
                })
                .setNeutralButton(R.string.button_delete, (dialogInterface, i) -> {
                    viewModel.deleteOtherNote(noteCardToEdit); // <-- DELETE NOTE FROM VIEWMODEL
                })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    // --- Navigation ---

    private void navigateToNextStep() {
        Log.d(TAG, "Navigating from AudioRecord to AddSummary.");
        // Use the action defined in the navigation graph
        if (navController != null && navController.getCurrentDestination() != null &&
                navController.getCurrentDestination().getId() == R.id.audioRecordFragment) { // Check current destination before navigating
            navController.navigate(R.id.action_audioRecordFragment_to_addSummaryFragment);
        } else {
            Log.e(TAG, "Cannot navigate: NavController is null or not on the correct fragment.");
        }
    }

    // --- Cleanup on Cancel ---

    private void cancelRecordingAndCleanup() {
        Log.d(TAG, "User confirmed cancellation. Cleaning up...");
        sessionFinishedOrCancelled = true;
        if (isBound && recordingService != null) {
            File encFileToCancel = recordingService.getEncryptedRecordingFile();
            // String encryptedDekToClear = recordingService.getEncryptedDEK_Base64(); // No need to "clear" from service, it will be nulled on stop
            recordingService.stopRecordingAndForeground();

            if (encFileToCancel != null && encFileToCancel.exists()) {
                Log.d(TAG, "Securely deleting ENCRYPTED audio file on cancel: " + encFileToCancel.getAbsolutePath());
                if (!executorService.isShutdown()) {
                    executorService.submit(() -> {
                        AESUtil.secureDelete(encFileToCancel);
                        Log.d(TAG, "Background secure delete finished for cancelled ENCRYPTED audio file.");
                    });
                } else {
                    Log.w(TAG,"Executor service shutdown, cannot delete file in background.");
                }
            }
        }
        viewModel.clearSensitiveSessionData(); // Clear from ViewModel as well
    }


    // --- Recording Indicator ---
    private void startRecordingIndicator() {
        if (recordingIndicator == null || recordingStatusText == null) return;
        recordingIndicator.setVisibility(View.VISIBLE);
        recordingStatusText.setText(R.string.status_recording);
        recordingStatusText.setTextColor(Color.RED);

        if (blinkRunnable == null) {
            blinkRunnable = new Runnable() {
                private boolean isVisible = true;
                @Override
                public void run() {
                    // Add checks for view availability and fragment state
                    if (getView() != null && isAdded() && isBound && recordingService != null && recordingService.isRecording() && !recordingService.isPaused()) {
                        isVisible = !isVisible;
                        if(recordingIndicator != null) recordingIndicator.setAlpha(isVisible ? 1.0f : 0.3f);
                        blinkHandler.postDelayed(this, 500);
                    } else {
                        blinkHandler.removeCallbacks(this);
                        if(recordingIndicator != null) recordingIndicator.setAlpha(1.0f);
                    }
                }
            };
        }
        blinkHandler.removeCallbacks(blinkRunnable);
        if(recordingIndicator != null) recordingIndicator.setAlpha(1.0f);
        blinkHandler.post(blinkRunnable);
    }
    private void pauseRecordingIndicator() {
        if (recordingIndicator == null || recordingStatusText == null) return;
        blinkHandler.removeCallbacks(blinkRunnable);
        recordingIndicator.setAlpha(1.0f);
        recordingIndicator.setVisibility(View.VISIBLE); // Should be visible when paused
        recordingStatusText.setText(R.string.status_paused);
        recordingStatusText.setTextColor(Color.parseColor("#FFA000")); // Example pause color
    }
    private void resumeRecordingIndicator() {
        startRecordingIndicator();
    }
    private void stopRecordingIndicator() {
        if (recordingIndicator == null) return;
        blinkHandler.removeCallbacks(blinkRunnable);
        recordingIndicator.setVisibility(View.INVISIBLE);

    }

    // --- Utility ---
    private String formatElapsedTime(long elapsedMillis) {
        long seconds = (elapsedMillis / 1000) % 60;
        long minutes = (elapsedMillis / (1000 * 60)) % 60;
        // long hours = (elapsedMillis / (1000 * 60 * 60)); // Add hours if needed
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
    }
}