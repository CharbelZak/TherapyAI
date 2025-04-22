package com.example.therapyai.ui.viewmodels;

import android.util.Log;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.therapyai.data.local.models.CardItem;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.util.Event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Objects;

public class SessionViewModel extends ViewModel {

    private static final String TAG = "SessionViewModel";

    // --- Session Identification ---
    private final MutableLiveData<CardItem> _selectedCard = new MutableLiveData<>();
    public LiveData<CardItem> selectedCard = _selectedCard; // Holds type, title, desc

    // --- Patient Data ---
    private final MutableLiveData<String> _patientData = new MutableLiveData<>(); // Store combined/decrypted data string
    public LiveData<String> patientData = _patientData;

    // --- Session Data Paths ---
    private final MutableLiveData<String> _rawAudioFilePath = new MutableLiveData<>();
    public LiveData<String> rawAudioFilePath = _rawAudioFilePath;

    private final MutableLiveData<String> _vrDataPath = new MutableLiveData<>(); // For VR sessions
    public LiveData<String> vrDataPath = _vrDataPath;

    private final MutableLiveData<String> _physioDataPath = new MutableLiveData<>(); // For Relaxation/VR
    public LiveData<String> physioDataPath = _physioDataPath;

    // --- Notes ---
    private final MutableLiveData<NoteCard> _summaryNote = new MutableLiveData<>();
    public LiveData<NoteCard> summaryNote = _summaryNote;

    private final MutableLiveData<List<NoteCard>> _otherNotes = new MutableLiveData<>(new ArrayList<>());
    public LiveData<List<NoteCard>> otherNotes = _otherNotes;

    private final MediatorLiveData<List<NoteCard>> _combinedNotes = new MediatorLiveData<>();
    public LiveData<List<NoteCard>> combinedNotes = _combinedNotes;

    // --- State ---
    private final MutableLiveData<Boolean> _isSummaryReady = new MutableLiveData<>(false);
    public LiveData<Boolean> isSummaryReady = _isSummaryReady;

    private final MutableLiveData<Boolean> _isLoading = new MutableLiveData<>(false);
    public LiveData<Boolean> isLoading = _isLoading;

    // --- Activity Action Triggers ---
    private final MutableLiveData<Event<Unit>> _triggerSubmit = new MutableLiveData<>();
    public LiveData<Event<Unit>> triggerSubmit = _triggerSubmit;

    private final MutableLiveData<Event<Unit>> _triggerDelete = new MutableLiveData<>();
    public LiveData<Event<Unit>> triggerDelete = _triggerDelete;

    // --- Navigation Control ---
    private final MutableLiveData<Event<NavigationCommand>> _navigationCommand = new MutableLiveData<>();
    public LiveData<Event<NavigationCommand>> navigationCommand = _navigationCommand;


    public SessionViewModel() {
        _combinedNotes.addSource(_summaryNote, summary -> combineNotes());
        _combinedNotes.addSource(_otherNotes, others -> combineNotes());
    }

    private void combineNotes() {
        NoteCard summary = _summaryNote.getValue();
        List<NoteCard> others = _otherNotes.getValue();
        if (others == null) others = Collections.emptyList();

        List<NoteCard> combined = new ArrayList<>();
        if (summary != null) {
            combined.add(summary);
        }
        combined.addAll(others);
        _combinedNotes.setValue(combined);
        Log.d(TAG, "Combined notes updated. Summary: " + (summary != null) + ", Others: " + others.size() + ", Total: " + combined.size());
    }

    // --- Setters called by Fragments ---

    public void setSelectedCard(CardItem card) {
        // Only set if not already set (prevent overwriting on config change)
        if (_selectedCard.getValue() == null) {
            _selectedCard.setValue(card);
            Log.d(TAG, "Selected Card set: " + (card != null ? card.getTitle() : "null"));
        }
    }

    public void setPatientData(String data) {
        if (!Objects.equals(_patientData.getValue(), data)) { // Avoid redundant updates
            _patientData.setValue(data);
            Log.d(TAG, "Patient data set.");
        }
    }

    public void setRawAudioFilePath(String path) {
        if (!Objects.equals(_rawAudioFilePath.getValue(), path)) {
            _rawAudioFilePath.setValue(path);
            Log.d(TAG, "Raw audio path set: " + path);
        }
    }
    public void setVrDataPath(String path) {
        if (!Objects.equals(_vrDataPath.getValue(), path)) {
            _vrDataPath.setValue(path);
            Log.d(TAG, "VR data path set: " + path);
        }
    }
    public void setPhysioDataPath(String path) {
        if (!Objects.equals(_physioDataPath.getValue(), path)) {
            _physioDataPath.setValue(path);
            Log.d(TAG, "Physio data path set: " + path);
        }
    }

    public void updateSummary(String content) {
        // Reuse existing logic from SendViewModel...
        if (content == null || content.trim().isEmpty()) {
            Log.w(TAG, "Attempted to update summary with empty content.");
            // If summary existed, clear its content but keep object
            NoteCard currentSummary = _summaryNote.getValue();
            if (currentSummary != null) {
                if (!currentSummary.getContent().isEmpty()) { // Only update if content changed
                    currentSummary.setContent("");
                    _summaryNote.setValue(currentSummary); // Trigger update
                }
            }
            // If summary didn't exist, don't create an empty one
            _isSummaryReady.setValue(false); // Mark as not ready
            return;
        }

        NoteCard currentSummary = _summaryNote.getValue();
        if (currentSummary != null) {
            if (!content.trim().equals(currentSummary.getContent())) { // Check if changed
                currentSummary.setContent(content.trim());
                _summaryNote.setValue(currentSummary); // Trigger update
                Log.d(TAG, "Summary content updated.");
            } else {
                Log.d(TAG,"Summary content unchanged.");
            }
        } else {
            // Create new summary if it didn't exist
            Log.d(TAG, "Creating new Summary note.");
            _summaryNote.setValue(new NoteCard("Summary", "", content.trim(), -1)); // Use -1 or specific index for summary
        }
        _isSummaryReady.setValue(true); // Mark as ready
        Log.d(TAG, "Summary updated and marked as ready.");
    }

    public void saveOtherNote(NoteCard noteToSave) {
        // Reuse existing logic...
        if (noteToSave == null || "Summary".equals(noteToSave.getTitle())) return;

        List<NoteCard> currentOthers = new ArrayList<>(_otherNotes.getValue() != null ? _otherNotes.getValue() : Collections.emptyList());
        int existingIndex = findNoteIndex(currentOthers, noteToSave); // Helper to find index

        if (existingIndex != -1) {
            currentOthers.set(existingIndex, noteToSave);
            Log.d(TAG,"Updated other note: " + noteToSave.getTitle());
        } else {
            if (noteToSave.getIndex() < 0) {
                noteToSave.setIndex(getNextGenericNoteIndex(currentOthers));
            }
            currentOthers.add(noteToSave);
            Log.d(TAG,"Added other note: " + noteToSave.getTitle());
        }
        _otherNotes.setValue(currentOthers);
    }

    public void deleteOtherNote(NoteCard noteToDelete) {
        // Reuse existing logic...
        if (noteToDelete == null || "Summary".equals(noteToDelete.getTitle())) return;
        List<NoteCard> currentOthers = new ArrayList<>(_otherNotes.getValue() != null ? _otherNotes.getValue() : Collections.emptyList());
        int indexToRemove = findNoteIndex(currentOthers, noteToDelete);

        if (indexToRemove != -1) {
            currentOthers.remove(indexToRemove);
            // Optional: Re-index if necessary
            _otherNotes.setValue(currentOthers);
            Log.d(TAG, "Deleted note: " + noteToDelete.getTitle());
        } else {
            Log.w(TAG, "Note not found for deletion: " + noteToDelete.getTitle());
        }
    }

    // Helper to find index based on your criteria (e.g., unique ID or title/index combo)
    private int findNoteIndex(List<NoteCard> notes, NoteCard target) {
        for (int i = 0; i < notes.size(); i++) {
            // Adjust this comparison based on how you uniquely identify notes
            // Using index AND title might be safer than just index if re-indexing happens
            if (notes.get(i).getIndex() == target.getIndex() && Objects.equals(notes.get(i).getTitle(), target.getTitle())) {
                return i;
            }
        }
        return -1;
    }

    private int getNextGenericNoteIndex(List<NoteCard> notes) {
        // Reuse existing logic...
        int maxIndex = -1;
        for (NoteCard note : notes) {
            if (!"Summary".equals(note.getTitle())) {
                maxIndex = Math.max(maxIndex, note.getIndex());
            }
        }
        return maxIndex + 1;
    }

    // --- Actions requested by Fragments ---

    public void requestSubmit() {
        // Add validation maybe
        if (Boolean.FALSE.equals(_isSummaryReady.getValue())) {
            Log.e(TAG, "Submit requested but summary not ready.");
            // TODO: Post an error event?
            return;
        }
        Log.d(TAG, "Submit session requested.");
        _isLoading.setValue(true);
        _triggerSubmit.setValue(new Event<>(Unit.INSTANCE));
    }

    public void requestDelete() {
        Log.d(TAG, "Delete session requested.");
        // Don't set loading here, Activity handles confirmation first
        _triggerDelete.setValue(new Event<>(Unit.INSTANCE));
    }

    // Call this after Activity completes upload/delete
    public void setLoading(boolean loading) {
        if (_isLoading.getValue() != loading) { // Avoid redundant updates
            _isLoading.setValue(loading);
        }
    }

    // --- Navigation ---
    public void navigateTo(int actionId) {
        _navigationCommand.setValue(new Event<>(new NavigationCommand.ToDirection(actionId)));
    }
    public void navigateBack() {
        _navigationCommand.setValue(new Event<>(NavigationCommand.Back.INSTANCE));
    }


    // --- Simple Unit class ---
    public static class Unit {
        public static final Unit INSTANCE = new Unit();
        private Unit() {}
    }

    // --- Navigation Command Sealed Class/Interface ---
    public static abstract class NavigationCommand {
        public static final class ToDirection extends NavigationCommand {
            public final int actionId;
            public ToDirection(int actionId) { this.actionId = actionId; }
        }
        public static final class Back extends NavigationCommand {
            public static final Back INSTANCE = new Back();
            private Back() {}
        }
        // Add more complex navigation types if needed (e.g., with arguments)
    }
}