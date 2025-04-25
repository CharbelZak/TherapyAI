package com.example.therapyai.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.remote.models.ProcessedDataEntryResponse;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class ProcessedDataAdapter extends RecyclerView.Adapter<ProcessedDataAdapter.ViewHolder> {
    private List<ProcessedDataEntryResponse> dataEntries;
    private final OnItemClickListener listener;
    private final SimpleDateFormat dateFormat;

    public interface OnItemClickListener {
        void onItemClick(ProcessedDataEntryResponse data);
    }

    public ProcessedDataAdapter(List<ProcessedDataEntryResponse> dataEntries, OnItemClickListener listener) {
        this.dataEntries = dataEntries;
        this.listener = listener;
        this.dateFormat = new SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault());
    }

    public void updateData(List<ProcessedDataEntryResponse> newData) {
        this.dataEntries = newData;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_processed_data, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ProcessedDataEntryResponse data = dataEntries.get(position);
        holder.titleTextView.setText(data.getTitle());
        holder.descriptionTextView.setText(data.getDescription());

        if (data.getProcessedAt() != null) {
            holder.dateTextView.setText(dateFormat.format(data.getProcessedAt()));
        } else {
            holder.dateTextView.setText("Processing...");
        }

        holder.itemView.setOnClickListener(v -> listener.onItemClick(data));
    }

    @Override
    public int getItemCount() {
        return dataEntries.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView titleTextView;
        TextView descriptionTextView;
        TextView dateTextView;

        ViewHolder(View itemView) {
            super(itemView);
            titleTextView = itemView.findViewById(R.id.titleTextView);
            descriptionTextView = itemView.findViewById(R.id.descriptionTextView);
            dateTextView = itemView.findViewById(R.id.dateTextView);
        }
    }
}