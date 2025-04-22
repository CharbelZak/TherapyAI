//package com.example.therapyai.ui.viewmodels;
//
//import android.util.Log;
//
//import androidx.lifecycle.LiveData;
//import androidx.lifecycle.MediatorLiveData;
//import androidx.lifecycle.MutableLiveData;
//import androidx.lifecycle.ViewModel;
//
//import com.example.therapyai.data.local.models.NoteCard;
//import com.example.therapyai.data.local.models.RecordingData;
//import com.example.therapyai.util.Event; // Simple wrapper class for single-fire events
//
//import java.util.ArrayList;
//import java.util.Collections;
//import java.util.List;
//import java.util.Optional;
//import java.util.stream.Collectors;
//import java.util.stream.Stream;
//
//public class SendViewModel extends ViewModel {
//
//    private static final String TAG = "SendViewModel";
//
//    private final MutableLiveData<String> _rawAudioFilePath = new MutableLiveData<>();
//    public LiveData<String> rawAudioFilePath = _rawAudioFilePath;
//
//    private final MutableLiveData<NoteCard> _summaryNote = new MutableLiveData<>();
//    public LiveData<NoteCard> summaryNote = _summaryNote; // Expose immutable LiveData
//
//    private final MutableLiveData<List<NoteCard>> _otherNotes = new MutableLiveData<>(new ArrayList<>());
//    public LiveData<List<NoteCard>> otherNotes = _otherNotes; // Expose immutable LiveData
//
//    // Combined list for the Review Fragment's RecyclerView
//    private final MediatorLiveData<List<NoteCard>> _combinedNotes = new MediatorLiveData<>();
//    public LiveData<List<NoteCard>> combinedNotes = _combinedNotes;
//
//    // State flags
//    private final MutableLiveData<Boolean> _isSummaryReady = new MutableLiveData<>(false);
//    public LiveData<Boolean> isSummaryReady = _isSummaryReady;
//
//    private final MutableLiveData<Boolean> _isLoading = new MutableLiveData<>(false);
//    public LiveData<Boolean> isLoading = _isLoading;
//
//    // Events for Activity actions
//    private final MutableLiveData<Event<Unit>> _triggerSubmit = new MutableLiveData<>();
//    public LiveData<Event<Unit>> triggerSubmit = _triggerSubmit;
//
//    private final MutableLiveData<Event<Unit>> _triggerDelete = new MutableLiveData<>();
//    public LiveData<Event<Unit>> triggerDelete = _triggerDelete;
//
//
//    public SendViewModel() {
//        // Combine summary and other notes whenever either changes
//        _combinedNotes.addSource(_summaryNote, summary -> combineNotes());
//        _combinedNotes.addSource(_otherNotes, others -> combineNotes());
//    }
//
//    private void combineNotes() {
//        NoteCard summary = _summaryNote.getValue();
//        List<NoteCard> others = _otherNotes.getValue();
//        if (others == null) others = Collections.emptyList();
//
//        // Create a new list, add summary first if it exists
//        List<NoteCard> combined = new ArrayList<>();
//        if (summary != null) {
//            combined.add(summary);
//        }
//        combined.addAll(others);
//        _combinedNotes.setValue(combined);
//        Log.d(TAG, "Combined notes updated. Summary: " + (summary != null) + ", Others: " + others.size() + ", Total: " + combined.size());
//    }
//
//    public void setInitialData(RecordingData data) {
//        if (data == null) {
//            Log.e(TAG, "Initial data cannot be null");
//            return;
//        }
//        _rawAudioFilePath.setValue(data.getRawAudioFilePath());
//
//        List<NoteCard> initialNotes = data.getNoteCards() != null ? new ArrayList<>(data.getNoteCards()) : new ArrayList<>();
//        Optional<NoteCard> initialSummary = initialNotes.stream()
//                .filter(n -> "Summary".equals(n.getTitle()))
//                .findFirst();
//
//        if (initialSummary.isPresent()) {
//            NoteCard summary = initialSummary.get();
//            _summaryNote.setValue(summary);
//            // Only set ready if content is not empty (handles edge case on recreation)
//            _isSummaryReady.setValue(summary.getContent() != null && !summary.getContent().trim().isEmpty());
//            // Remove summary from the list before setting other notes
//            initialNotes.remove(summary);
//        } else {
//            _isSummaryReady.setValue(false); // Ensure it's false if no summary initially
//        }
//
//        _otherNotes.setValue(initialNotes); // Set remaining notes
//        Log.d(TAG, "Initial data set. Path: " + data.getRawAudioFilePath() + ", Summary Found: " + initialSummary.isPresent() + ", Other Notes: " + initialNotes.size());
//    }
//
//    public void updateSummary(String content) {
//        if (content == null || content.trim().isEmpty()) {
//            Log.w(TAG, "Attempted to update summary with empty content.");
//            _isSummaryReady.setValue(false);
//            // Optionally clear the summary note or keep it empty
//            NoteCard currentSummary = _summaryNote.getValue();
//            if (currentSummary != null) {
//                currentSummary.setContent(""); // Keep the object but clear content
//                _summaryNote.setValue(currentSummary); // Trigger update
//            }
//            return;
//        }
//
//        NoteCard currentSummary = _summaryNote.getValue();
//        if (currentSummary != null) {
//            currentSummary.setContent(content.trim());
//            _summaryNote.setValue(currentSummary); // Trigger update
//        } else {
//            // Create new summary if it didn't exist
//            _summaryNote.setValue(new NoteCard("Summary", "", content.trim(), 0));
//        }
//        _isSummaryReady.setValue(true); // Summary is now valid
//        Log.d(TAG, "Summary updated and marked as ready.");
//    }
//
//    // Method to update or add a non-summary note
//    public void saveOtherNote(NoteCard noteToSave) {
//        if (noteToSave == null || "Summary".equals(noteToSave.getTitle())) {
//            Log.e(TAG, "Cannot save null or Summary note via saveOtherNote");
//            return;
//        }
//
//        List<NoteCard> currentOthers = new ArrayList<>(_otherNotes.getValue() != null ? _otherNotes.getValue() : Collections.emptyList());
//        int existingIndex = -1;
//        for (int i = 0; i < currentOthers.size(); i++) {
//            // Assuming notes have unique IDs or compare titles/timestamps if appropriate
//            if (currentOthers.get(i).getIndex() == noteToSave.getIndex() && currentOthers.get(i).getTitle().equals(noteToSave.getTitle())) {
//                existingIndex = i;
//                break;
//            }
//        }
//
//        if (existingIndex != -1) {
//            currentOthers.set(existingIndex, noteToSave); // Update existing
//        } else {
//            // Assign next index if it's a new note (or ensure index is correctly managed)
//            if (noteToSave.getIndex() < 0) { // Simple check if index needs setting
//                noteToSave.setIndex(getNextGenericNoteIndex(currentOthers));
//            }
//            currentOthers.add(noteToSave); // Add new
//        }
//        _otherNotes.setValue(currentOthers);
//    }
//
//    public void deleteOtherNote(NoteCard noteToDelete) {
//        if (noteToDelete == null || "Summary".equals(noteToDelete.getTitle())) {
//            Log.e(TAG, "Cannot delete null or Summary note via deleteOtherNote");
//            return;
//        }
//        List<NoteCard> currentOthers = new ArrayList<>(_otherNotes.getValue() != null ? _otherNotes.getValue() : Collections.emptyList());
//        boolean removed = currentOthers.removeIf(n -> n.getIndex() == noteToDelete.getIndex() && n.getTitle().equals(noteToDelete.getTitle())); // Adjust comparison logic if needed
//        if(removed) {
//            // Optional: Re-index remaining notes if index order matters strictly
//            // for (int i = 0; i < currentOthers.size(); i++) { currentOthers.get(i).setIndex(i); }
//            _otherNotes.setValue(currentOthers);
//            Log.d(TAG, "Deleted note: " + noteToDelete.getTitle());
//        } else {
//            Log.w(TAG, "Note not found for deletion: " + noteToDelete.getTitle());
//        }
//    }
//
//    private int getNextGenericNoteIndex(List<NoteCard> notes) {
//        // A simple way to get next index, assuming they start from 0 or 1
//        return notes.size();
//    }
//
//
//    public void submitSession() {
//        if (Boolean.FALSE.equals(_isSummaryReady.getValue()) || _summaryNote.getValue() == null || _summaryNote.getValue().getContent().trim().isEmpty()) {
//            Log.e(TAG, "Submit blocked: Summary is not ready or empty.");
//            // Consider adding an event to notify UI to show an error
//            return;
//        }
//        Log.d(TAG, "Submit session triggered.");
//        _isLoading.setValue(true);
//        _triggerSubmit.setValue(new Event<>(Unit.INSTANCE));
//    }
//
//    public void deleteSession() {
//        Log.d(TAG, "Delete session triggered.");
//        _isLoading.setValue(true);
//        _triggerDelete.setValue(new Event<>(Unit.INSTANCE));
//    }
//
//    // Call this after upload/delete completes or fails
//    public void setLoading(boolean loading) {
//        _isLoading.setValue(loading);
//    }
//
//    public static class Unit {
//        public static final Unit INSTANCE = new Unit();
//        private Unit() {}
//    }
//}