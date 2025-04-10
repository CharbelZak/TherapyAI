package com.example.therapyai.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.NoteCard;

import java.util.List;

public class NoteCardAdapter extends RecyclerView.Adapter<NoteCardAdapter.NoteCardViewHolder> {

    private final List<NoteCard> noteCards;
    private final OnNoteCardClickListener listener;

    public interface OnNoteCardClickListener {
        void onNoteCardClick(NoteCard noteCard);
    }

    public NoteCardAdapter(List<NoteCard> noteCards, OnNoteCardClickListener listener) {
        this.noteCards = noteCards;
        this.listener = listener;
    }

    @NonNull
    @Override
    public NoteCardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_note_card_editable, parent, false);
        return new NoteCardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull NoteCardViewHolder holder, int position) {
        NoteCard noteCard = noteCards.get(position);
        holder.titleTextView.setText(noteCard.getTitle());
        holder.descriptionTextView.setText(noteCard.getContent());
        holder.tvNoteTimestamp.setText(noteCard.getTimestamp());


//        holder.editButton.setOnClickListener(v -> {
//            if (listener != null) {
//                listener.onNoteCardClick(noteCard);
//            }
//        });

        // Make the whole card clickable
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onNoteCardClick(noteCard);
            }
        });
    }

    @Override
    public int getItemCount() {
        return noteCards.size();
    }

    static class NoteCardViewHolder extends RecyclerView.ViewHolder {
        TextView titleTextView;
        TextView descriptionTextView;
        TextView tvNoteTimestamp;
//        ImageButton editButton;

        public NoteCardViewHolder(@NonNull View itemView) {
            super(itemView);
            titleTextView = itemView.findViewById(R.id.titleTextView);
            descriptionTextView = itemView.findViewById(R.id.descriptionTextView);
            tvNoteTimestamp = itemView.findViewById(R.id.tvNoteTimestamp);
//            editButton = itemView.findViewById(R.id.editButton);
        }
    }
}