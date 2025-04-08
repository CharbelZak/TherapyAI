package com.example.therapyai.ui.adapters;

import android.content.Context;
import android.graphics.Color; // For sentiment coloring maybe
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout; // Or ConstraintLayout
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.SentimentScore;
import com.example.therapyai.data.local.models.TimedNote;
import com.example.therapyai.data.local.models.TranscriptEntry;
// Import helper for finding notes by time if needed
import java.util.List;
import java.util.ArrayList;
import java.util.stream.Collectors;


public class FinalTranscriptAdapter extends RecyclerView.Adapter<FinalTranscriptAdapter.TranscriptViewHolder> {

    private List<TranscriptEntry> transcriptEntries = new ArrayList<>();
    private List<TimedNote> timedNotes = new ArrayList<>(); // Keep a reference to all timed notes
    private final Context context;
    private OnTranscriptItemClickListener listener; // Optional: if interaction needed

    public interface OnTranscriptItemClickListener {
        void onSentenceClick(TranscriptEntry entry, boolean isPatientSentence);
        // Add other interactions if needed
    }

    public FinalTranscriptAdapter(Context context, OnTranscriptItemClickListener listener) {
        this.context = context;
        this.listener = listener; // Can be null
    }

    // Set both transcript and timed notes together
    public void setData(List<TranscriptEntry> entries, List<TimedNote> notes) {
        this.transcriptEntries = (entries != null) ? new ArrayList<>(entries) : new ArrayList<>();
        this.timedNotes = (notes != null) ? new ArrayList<>(notes) : new ArrayList<>();
        notifyDataSetChanged(); // Use DiffUtil for efficiency
    }

    @NonNull
    @Override
    public TranscriptViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // Create a new layout R.layout.item_transcript_entry for this
        View view = LayoutInflater.from(context).inflate(R.layout.item_transcript_entry, parent, false);
        return new TranscriptViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TranscriptViewHolder holder, int position) {
        TranscriptEntry entry = transcriptEntries.get(position);
        // Find timed notes relevant to this entry's time range
        List<TimedNote> relevantNotes = findNotesForEntry(entry);
        holder.bind(entry, relevantNotes, listener);
    }

    @Override
    public int getItemCount() {
        return transcriptEntries.size();
    }

    // Helper method to find timed notes around the time of a transcript entry
    // This logic might need refinement based on how timestamps are represented and associated
    private List<TimedNote> findNotesForEntry(TranscriptEntry entry) {
        if (timedNotes.isEmpty()) {
            return new ArrayList<>();
        }

        float entryStartTime = -1f, entryEndTime = -1f;
        String startTimeStr = entry.getTherapistSentenceTime();
        String endTimeStr = entry.getPatientSentenceTime();

        // Get start time (usually therapist)
        if (startTimeStr != null && !startTimeStr.isEmpty()) {
            entryStartTime = parseTimeToSeconds(startTimeStr);
        }
        // Get end time (usually patient)
        if (endTimeStr != null && !endTimeStr.isEmpty()) {
            entryEndTime = parseTimeToSeconds(endTimeStr);
        }

        // If only one timestamp exists, use it as both start and end for finding notes
        if (entryStartTime == -1f && entryEndTime != -1f) entryStartTime = entryEndTime;
        if (entryEndTime == -1f && entryStartTime != -1f) entryEndTime = entryStartTime;

        // If no valid time, cannot find notes
        if (entryStartTime == -1f) return new ArrayList<>();

        // Find notes whose time falls between entryStartTime and entryEndTime (inclusive or slightly padded)
        final float start = entryStartTime;
        final float end = entryEndTime;
        float tolerance = 1.0f; // Allow notes 1 second before/after the range

        return timedNotes.stream()
                .filter(note -> {
                    float noteTime = note.getTimeInSeconds(); // Use helper from TimedNote
                    return noteTime >= (start - tolerance) && noteTime <= (end + tolerance);
                })
                .collect(Collectors.toList());
    }

    // Simple time parser (HH:MM:SS or MM:SS or SS.s -> float seconds) - duplicates helper in TimedNote, centralize later
    private float parseTimeToSeconds(String timeStr) {
        try {
            if (timeStr == null || timeStr.isEmpty()) return -1f;
            String[] parts = timeStr.split(":");
            if (parts.length == 3) { // HH:mm:ss
                return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Float.parseFloat(parts[2]);
            } else if (parts.length == 2) { // mm:ss
                return Integer.parseInt(parts[0]) * 60 + Float.parseFloat(parts[1]);
            } else { // Assume seconds as float/int
                return Float.parseFloat(timeStr);
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return -1f; // Error parsing
        }
    }


    // --- ViewHolder ---
    static class TranscriptViewHolder extends RecyclerView.ViewHolder {
        TextView tvTherapistTime, tvTherapistSentence;
        TextView tvPatientTime, tvPatientSentence;
        LinearLayout timedNotesContainer; // Layout to dynamically add timed notes
        View sentimentIndicator; // Optional: Visual cue for sentiment

        TranscriptViewHolder(@NonNull View itemView) {
            super(itemView);
            // Find views from R.layout.item_transcript_entry
            tvTherapistTime = itemView.findViewById(R.id.tvTranscriptTherapistTime); // Example ID
            tvTherapistSentence = itemView.findViewById(R.id.tvTranscriptTherapistSentence); // Example ID
            tvPatientTime = itemView.findViewById(R.id.tvTranscriptPatientTime); // Example ID
            tvPatientSentence = itemView.findViewById(R.id.tvTranscriptPatientSentence); // Example ID
            timedNotesContainer = itemView.findViewById(R.id.llTranscriptTimedNotesContainer); // Example ID
            sentimentIndicator = itemView.findViewById(R.id.viewTranscriptSentimentIndicator); // Example ID (Optional)
        }

        void bind(TranscriptEntry entry, List<TimedNote> notes, OnTranscriptItemClickListener listener) {
            // Therapist part
            if (entry.getTherapistSentence() != null && !entry.getTherapistSentence().isEmpty()) {
                tvTherapistTime.setText(formatTime(entry.getTherapistSentenceTime()));
                tvTherapistSentence.setText(entry.getTherapistSentence());
                tvTherapistTime.setVisibility(View.VISIBLE);
                tvTherapistSentence.setVisibility(View.VISIBLE);
                if (listener != null) {
                    tvTherapistSentence.setOnClickListener(v -> listener.onSentenceClick(entry, false));
                }
            } else {
                tvTherapistTime.setVisibility(View.GONE);
                tvTherapistSentence.setVisibility(View.GONE);
            }

            // Patient part
            if (entry.getPatientSentence() != null && !entry.getPatientSentence().isEmpty()) {
                tvPatientTime.setText(formatTime(entry.getPatientSentenceTime()));
                tvPatientSentence.setText(entry.getPatientSentence());
                tvPatientTime.setVisibility(View.VISIBLE);
                tvPatientSentence.setVisibility(View.VISIBLE);
                if (listener != null) {
                    tvPatientSentence.setOnClickListener(v -> listener.onSentenceClick(entry, true));
                }
            } else {
                tvPatientTime.setVisibility(View.GONE);
                tvPatientSentence.setVisibility(View.GONE);
            }

            // Populate Timed Notes
            timedNotesContainer.removeAllViews(); // Clear previous notes
            if (notes != null && !notes.isEmpty()) {
                timedNotesContainer.setVisibility(View.VISIBLE);
                LayoutInflater inflater = LayoutInflater.from(itemView.getContext());
                for (TimedNote note : notes) {
                    // Inflate a simple layout for each note (e.g., R.layout.item_timed_note)
                    View noteView = inflater.inflate(R.layout.item_timed_note, timedNotesContainer, false);
                    TextView tvNoteTime = noteView.findViewById(R.id.tvTimedNoteTime); // Example ID
                    TextView tvNoteText = noteView.findViewById(R.id.tvTimedNoteText); // Example ID
                    tvNoteTime.setText(formatTime(note.getTime()));
                    tvNoteText.setText(note.getNote());
                    timedNotesContainer.addView(noteView);
                }
            } else {
                timedNotesContainer.setVisibility(View.GONE);
            }

            // Optional: Update sentiment indicator based on entry.getSentimentScore()
            if (sentimentIndicator != null && entry.getSentimentScore() != null) {
                sentimentIndicator.setBackgroundColor(getSentimentColor(entry.getSentimentScore()));
                sentimentIndicator.setVisibility(View.VISIBLE);
            } else if (sentimentIndicator != null){
                sentimentIndicator.setVisibility(View.GONE);
            }
        }

        // Helper to format time string (e.g., "123.4" -> "02:03")
        private String formatTime(String timeSecondsStr) {
            try {
                if (timeSecondsStr == null || timeSecondsStr.isEmpty()) return "--:--";
                float totalSeconds = parseTimeToSeconds(timeSecondsStr);
                if (totalSeconds < 0) return "--:--";
                int minutes = (int) (totalSeconds / 60);
                int seconds = (int) (totalSeconds % 60);
                return String.format("%02d:%02d", minutes, seconds);
            } catch (NumberFormatException e) {
                return "--:--"; // Fallback
            }
        }

        // Helper to determine color based on sentiment
        private int getSentimentColor(SentimentScore score) {
            // Simple logic: dominant sentiment determines color
            float pos = score.getPositive();
            float neg = score.getNegative();
            float neu = score.getNeutral();

            if (pos > neg && pos > neu) return Color.parseColor("#4CAF50"); // Green (Positive)
            if (neg > pos && neg > neu) return Color.parseColor("#F44336"); // Red (Negative)
            // Prioritize negative > positive > neutral if equal
            if (neg == pos && neg > neu) return Color.parseColor("#FF9800"); // Orange (Mixed/Conflict)
            // Default to Neutral (Grey or slightly off-white)
            return Color.parseColor("#9E9E9E"); // Grey (Neutral)

            // Alternative: blend colors? More complex.
        }
        // Duplicated time parser - refactor this to a common Util class
        private float parseTimeToSeconds(String timeStr) {
            try {
                if (timeStr == null || timeStr.isEmpty()) return -1f;
                String[] parts = timeStr.split(":");
                if (parts.length == 3) { // HH:mm:ss
                    return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Float.parseFloat(parts[2]);
                } else if (parts.length == 2) { // mm:ss
                    return Integer.parseInt(parts[0]) * 60 + Float.parseFloat(parts[1]);
                } else { // Assume seconds as float/int
                    return Float.parseFloat(timeStr);
                }
            } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                return -1f; // Error parsing
            }
        }

    }
}