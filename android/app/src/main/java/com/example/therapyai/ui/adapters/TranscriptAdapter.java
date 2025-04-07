package com.example.therapyai.ui.adapters;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.remote.models.SessionTranscript;

import java.util.List;
import java.util.ArrayList;
import java.util.Objects;

public class TranscriptAdapter extends RecyclerView.Adapter<TranscriptAdapter.ViewHolder> {

    private List<SessionTranscript> transcriptData;
    private List<String> originalTexts;
    private List<String> originalSpeakers; // Store original speakers too
    private Context context;
    private boolean changesMade = false;

    public TranscriptAdapter(List<SessionTranscript> transcriptData, Context context) {
        this.transcriptData = transcriptData != null ? transcriptData : new ArrayList<>(); // Handle null input
        this.context = context;
        storeOriginals(); // Store originals on init
    }

    private void storeOriginals() {
        originalTexts = new ArrayList<>();
        originalSpeakers = new ArrayList<>();
        for (SessionTranscript transcript : this.transcriptData) {
            originalTexts.add(transcript.getText());
            originalSpeakers.add(transcript.getSpeaker());
        }
        changesMade = false; // Reset changes flag
    }

    // Method to get the current (possibly edited) data list
    public List<SessionTranscript> getCurrentData() {
        return transcriptData;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_transcript, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        // ... (binding logic remains the same)

        SessionTranscript transcript = transcriptData.get(position);
        holder.speakerTextView.setText(transcript.getSpeaker() + ":");

        if (holder.textWatcher != null) {
            holder.textEditText.removeTextChangedListener(holder.textWatcher);
        }
        holder.textEditText.setText(transcript.getText());
        holder.textWatcher = new MyTextWatcher(holder);
        holder.textEditText.addTextChangedListener(holder.textWatcher);
    }

    @Override
    public int getItemCount() {
        return transcriptData.size();
    }

    public void updateData(List<SessionTranscript> newData) {
        this.transcriptData.clear();
        if (newData != null) {
            this.transcriptData.addAll(newData);
        }
        storeOriginals(); // Update originals and reset flag
        notifyDataSetChanged();
    }

    public boolean hasChanges() {
        if (transcriptData.size() != originalTexts.size()) return true; // Size mismatch is a change

        for (int i = 0; i < transcriptData.size(); i++) {
            // Check both text and speaker against originals
            if (!Objects.equals(transcriptData.get(i).getText(), originalTexts.get(i)) ||
                    !Objects.equals(transcriptData.get(i).getSpeaker(), originalSpeakers.get(i))) {
                return true;
            }
        }
        return changesMade; // Return flag if set by direct interaction like speaker swap
    }


    // --- ViewHolder ---
    public class ViewHolder extends RecyclerView.ViewHolder {
        TextView speakerTextView;
        EditText textEditText;
        MyTextWatcher textWatcher;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            speakerTextView = itemView.findViewById(R.id.speakerTextView);
            textEditText = itemView.findViewById(R.id.textEditText);

            speakerTextView.setOnClickListener(v -> {
                int currentPosition = getBindingAdapterPosition(); // Use getBindingAdapterPosition
                if (currentPosition != RecyclerView.NO_POSITION) {
                    SessionTranscript item = transcriptData.get(currentPosition);
                    String currentSpeaker = item.getSpeaker();
                    String newSpeaker = "Patient".equals(currentSpeaker) ? "Therapist" : "Patient"; // Simple swap logic
                    item.setSpeaker(newSpeaker);
                    notifyItemChanged(currentPosition);
                    // Check against original to set changesMade accurately
                    if (currentPosition < originalSpeakers.size() && !Objects.equals(newSpeaker, originalSpeakers.get(currentPosition))) {
                        changesMade = true;
                    }
                }
            });
        }
    }

    // --- TextWatcher Implementation ---
    private class MyTextWatcher implements TextWatcher {
        private ViewHolder holder;

        MyTextWatcher(ViewHolder holder) {
            this.holder = holder;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {}

        @Override
        public void afterTextChanged(Editable s) {
            int position = holder.getBindingAdapterPosition(); // Use getBindingAdapterPosition
            if (position != RecyclerView.NO_POSITION && position < transcriptData.size()) {
                String newText = s.toString();
                transcriptData.get(position).setText(newText);
                // Check against original to set changesMade accurately
                if (position < originalTexts.size() && !Objects.equals(newText, originalTexts.get(position))) {
                    changesMade = true;
                }
            }
        }
    }
}