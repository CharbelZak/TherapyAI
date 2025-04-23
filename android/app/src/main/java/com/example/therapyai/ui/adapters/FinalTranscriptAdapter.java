package com.example.therapyai.ui.adapters;

import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.SentimentScore;
import com.example.therapyai.data.local.models.TimedNote;
import com.example.therapyai.data.local.models.TranscriptEntry;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.stream.Collectors;

import android.os.Handler;
import android.os.Looper;


public class FinalTranscriptAdapter extends RecyclerView.Adapter<FinalTranscriptAdapter.TranscriptViewHolder> {

    private List<TranscriptEntry> transcriptEntries = new ArrayList<>();
    private List<TimedNote> timedNotes = new ArrayList<>();
    private final Context context;
    private OnTranscriptItemClickListener listener;

    private int highlightedPosition = RecyclerView.NO_POSITION;
    private final Handler highlightHandler = new Handler(Looper.getMainLooper());
    private Runnable clearHighlightRunnable = null;
    private static final long HIGHLIGHT_DURATION_MS = 1000;


    public interface OnTranscriptItemClickListener {
        void onSentenceClick(TranscriptEntry entry, boolean isPatientSentence);
    }

    public FinalTranscriptAdapter(Context context, OnTranscriptItemClickListener listener) {
        this.context = context;
        this.listener = listener;
    }


    public void setData(List<TranscriptEntry> entries, List<TimedNote> notes) {
        int oldHighlight = highlightedPosition;
        if (clearHighlightRunnable != null) {
            highlightHandler.removeCallbacks(clearHighlightRunnable);
            clearHighlightRunnable = null;
        }
        highlightedPosition = RecyclerView.NO_POSITION;
        if (oldHighlight != RecyclerView.NO_POSITION && oldHighlight < getItemCount()) {
             notifyItemChanged(oldHighlight, "CLEAR_HIGHLIGHT");
        }

        this.transcriptEntries = (entries != null) ? new ArrayList<>(entries) : new ArrayList<>();
        this.timedNotes = (notes != null) ? new ArrayList<>(notes) : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TranscriptViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_transcript_entry, parent, false);
        return new TranscriptViewHolder(view);
    }


    @Override
    public void onBindViewHolder(@NonNull TranscriptViewHolder holder,
                                 int position) {
        TranscriptEntry entry = transcriptEntries.get(position);
        List<TimedNote> relevantNotes = findNotesForEntry(entry);
        boolean shouldHighlight = (position == highlightedPosition);
        holder.bind(entry, relevantNotes, listener, shouldHighlight); // Pass current state
    }

    @Override
    public void onBindViewHolder(@NonNull TranscriptViewHolder holder,
                                 int position,
                                 @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            // No payload, do a full bind
            onBindViewHolder(holder, position);
        } else {
            // Process payloads - e.g., handle highlight change without rebinding everything
            boolean highlightChanged = false;
            for (Object payload : payloads) {
                if ("SET_HIGHLIGHT".equals(payload)) {
                    holder.setHighlightState(true);
                    highlightChanged = true;
                } else if ("CLEAR_HIGHLIGHT".equals(payload)) {
                    holder.setHighlightState(false);
                    highlightChanged = true;
                }
            }
            // If highlight wasn't the only change (or no specific payload logic), do a full bind anyway
            if (!highlightChanged) {
                onBindViewHolder(holder, position);
            }
        }
    }


    @Override
    public int getItemCount() {
        return transcriptEntries.size();
    }

    private List<TimedNote> findNotesForEntry(TranscriptEntry entry) {
        if (timedNotes.isEmpty()) {
            return new ArrayList<>();
        }
        float entryStartTime = parseTimeToSeconds(entry.getTherapistSentenceTime());
        float entryEndTime = parseTimeToSeconds(entry.getPatientSentenceTime());

        if (entryStartTime == -1f && entryEndTime != -1f) entryStartTime = entryEndTime;
        if (entryEndTime == -1f && entryStartTime != -1f) entryEndTime = entryStartTime;
        if (entryStartTime == -1f) return new ArrayList<>();

        if (entryStartTime > entryEndTime && entryEndTime != -1f) {
            entryStartTime = entryEndTime;
        }

        final float start = entryStartTime;
        final float end = entryEndTime;
        float tolerance = 1.0f;

        return timedNotes.stream()
                .filter(note -> {
                    float noteTime = note.getTimeInSeconds();
                    return noteTime >= (start - tolerance) && noteTime <= (end + tolerance);
                })
                .collect(Collectors.toList());
    }

    private float parseTimeToSeconds(String timeStr) {
        try {
            if (timeStr == null || timeStr.isEmpty()) return -1f;
            String[] parts = timeStr.split(":");
            if (parts.length == 3) { // HH:mm:ss.s
                return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Float.parseFloat(parts[2]);
            } else if (parts.length == 2) { // mm:ss.s
                return Integer.parseInt(parts[0]) * 60 + Float.parseFloat(parts[1]);
            } else {
                return Float.parseFloat(timeStr);
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return -1f;
        }
    }

    private String formatSecondsToMmSs(float totalSeconds) {
        if (totalSeconds < 0) return "--:--";
        int minutes = (int) (totalSeconds / 60);
        int seconds = (int) (totalSeconds % 60);
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
    }

    public void setHighlightPosition(int position) {
        if (position < 0 || position >= getItemCount()) {
            position = RecyclerView.NO_POSITION; // Ensure valid index or NO_POSITION
        }
        if (highlightedPosition == position) return;

        if (clearHighlightRunnable != null) {
            highlightHandler.removeCallbacks(clearHighlightRunnable);
            clearHighlightRunnable = null;
        }

        int previousHighlight = highlightedPosition;
        highlightedPosition = position;

        // Notify previous item to remove highlight
        if (previousHighlight != RecyclerView.NO_POSITION) {
            notifyItemChanged(previousHighlight, "CLEAR_HIGHLIGHT");
        }
        // Notify new item to add highlight
        if (highlightedPosition != RecyclerView.NO_POSITION) {
            notifyItemChanged(highlightedPosition, "SET_HIGHLIGHT");

            // Schedule removal of highlight
            clearHighlightRunnable = () -> {
                int currentHighlight = highlightedPosition; // Capture current value
                if (currentHighlight != RecyclerView.NO_POSITION) {
                    highlightedPosition = RecyclerView.NO_POSITION; // Update state *before* notifying
                    notifyItemChanged(currentHighlight, "CLEAR_HIGHLIGHT");
                }
                clearHighlightRunnable = null; // Clear runnable reference
            };
            highlightHandler.postDelayed(clearHighlightRunnable, HIGHLIGHT_DURATION_MS);
        }
    }


    static class TranscriptViewHolder extends RecyclerView.ViewHolder {
        TextView tvTherapistTime, tvTherapistSentence;
        TextView tvPatientTime, tvPatientSentence;
        LinearLayout timedNotesContainer;
        View sentimentIndicator;

        TextView tvTherapistLabel, tvPatientLabel;
        LinearLayout llTherapistBlock, llPatientBlock;
        View rootView;

        TranscriptViewHolder(@NonNull View itemView) {
            super(itemView);
            rootView = itemView;
            llTherapistBlock = itemView.findViewById(R.id.llTherapistBlock);
            tvTherapistLabel = itemView.findViewById(R.id.tvTranscriptTherapistLabel);
            tvTherapistTime = itemView.findViewById(R.id.tvTranscriptTherapistTime);
            tvTherapistSentence = itemView.findViewById(R.id.tvTranscriptTherapistSentence);

            llPatientBlock = itemView.findViewById(R.id.llPatientBlock);
            tvPatientLabel = itemView.findViewById(R.id.tvTranscriptPatientLabel);
            tvPatientTime = itemView.findViewById(R.id.tvTranscriptPatientTime);
            tvPatientSentence = itemView.findViewById(R.id.tvTranscriptPatientSentence);

            timedNotesContainer = itemView.findViewById(R.id.llTranscriptTimedNotesContainer);
            sentimentIndicator = itemView.findViewById(R.id.viewTranscriptSentimentIndicator);
        }

        void setHighlightState(boolean highlighted) {
            Log.d("AdapterHighlight", "Setting highlight state for pos " + getAdapterPosition() + " to " + highlighted);
            rootView.setActivated(highlighted);
        }


        void bind(TranscriptEntry entry, List<TimedNote> notes,
                  OnTranscriptItemClickListener listener,
                  boolean isHighlighted)
        {
            setHighlightState(isHighlighted);

            // Therapist part
            boolean therapistSaidSomething = entry.getTherapistSentence() != null && !entry.getTherapistSentence().isEmpty();
            llTherapistBlock.setVisibility(therapistSaidSomething ? View.VISIBLE : View.GONE);
            if (therapistSaidSomething) {
                tvTherapistTime.setText(formatTime(entry.getTherapistSentenceTime()));
                tvTherapistSentence.setText(entry.getTherapistSentence());
            }

            // Patient part
            boolean patientSaidSomething = entry.getPatientSentence() != null && !entry.getPatientSentence().isEmpty();
            llPatientBlock.setVisibility(patientSaidSomething ? View.VISIBLE : View.GONE);
            if (patientSaidSomething) {
                tvPatientTime.setText(formatTime(entry.getPatientSentenceTime()));
                tvPatientSentence.setText(entry.getPatientSentence());
            }

            // Click listeners maybe we can add something in the future
            if (listener != null) {
                if (therapistSaidSomething) {
                    // llTherapistBlock.setOnClickListener(v -> listener.onSentenceClick(entry, false));
                }
                if (patientSaidSomething) {
                    // llPatientBlock.setOnClickListener(v -> listener.onSentenceClick(entry, true));
                }
            }

            // Populate Timed Notes
            timedNotesContainer.removeAllViews();
            if (notes != null && !notes.isEmpty()) {
                timedNotesContainer.setVisibility(View.VISIBLE);
                LayoutInflater inflater = LayoutInflater.from(itemView.getContext());
                for (TimedNote note : notes) {
                    View noteView = inflater.inflate(R.layout.item_timed_note, timedNotesContainer, false);
                    TextView tvNoteTime = noteView.findViewById(R.id.tvTimedNoteTime);
                    TextView tvNoteText = noteView.findViewById(R.id.tvTimedNoteText);
                    if (tvNoteTime != null && tvNoteText != null) {
                        tvNoteTime.setText(formatTime(note.getTime()));
                        tvNoteText.setText(note.getNote());
                        timedNotesContainer.addView(noteView);
                    }
                }
            } else {
                timedNotesContainer.setVisibility(View.GONE);
            }

            if (sentimentIndicator != null) {
                if (entry.getSentimentScore() != null) {
                    sentimentIndicator.setBackgroundColor(getSentimentColor(entry.getSentimentScore()));
                    sentimentIndicator.setVisibility(View.VISIBLE);
                } else {
                    sentimentIndicator.setVisibility(View.GONE);
                }
            }
        }

        private float parseTimeToSeconds(String timeStr) {
            try {
                if (timeStr == null || timeStr.isEmpty()) return -1f;
                String[] parts = timeStr.split(":");
                if (parts.length == 3) { // HH:mm:ss.s
                    return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Float.parseFloat(parts[2]);
                } else if (parts.length == 2) { // mm:ss.s
                    return Integer.parseInt(parts[0]) * 60 + Float.parseFloat(parts[1]);
                } else { // Assume seconds as float/int
                    return Float.parseFloat(timeStr);
                }
            } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                return -1f;
            }
        }

        private String formatTime(String timeStr) {
            float seconds = parseTimeToSeconds(timeStr);
            if (seconds < 0) return "--:--";
            int minutes = (int) (seconds / 60);
            int secs = (int) (seconds % 60);
            return String.format(Locale.getDefault(), "%02d:%02d", minutes, secs);
        }


        private int getSentimentColor(SentimentScore score) {
            float pos = score.getPositive();
            float neg = score.getNegative();
            float neu = score.getNeutral();
            // Prioritize Negative > Positive > Neutral
            if (neg > pos && neg >= neu) return Color.parseColor("#F44336"); // Red
            if (pos > neg && pos >= neu) return Color.parseColor("#4CAF50"); // Green
            // If pos==neg and both > neu, maybe orange?
            if (pos == neg && pos > neu) return Color.parseColor("#FF9800"); // Orange (Mixed/Conflict) - Optional
            // Otherwise Neutral
            return Color.parseColor("#9E9E9E"); // Grey
        }
    }
}
