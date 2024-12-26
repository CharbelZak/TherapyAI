package com.example.therapyai.search;


import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.models.DataEntry;
import com.example.therapyai.models.Profile;
import com.example.therapyai.search.DataEntryActivity;
import com.example.therapyai.search.ProfileActivity;

import java.util.ArrayList;
import java.util.List;

public class SearchAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_PROFILE = 1;
    private static final int VIEW_TYPE_DATAENTRY = 2;

    private List<Object> results = new ArrayList<>();
    private Context context;

    public SearchAdapter(Context context) {
        this.context = context;
    }

    public void setResults(List<Object> newResults) {
        this.results = newResults;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        Object item = results.get(position);
        if (item instanceof Profile) {
            return VIEW_TYPE_PROFILE;
        } else {
            return VIEW_TYPE_DATAENTRY;
        }
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_PROFILE) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_profile, parent, false);
            return new ProfileViewHolder(view);
        } else {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_data_entry, parent, false);
            return new DataEntryViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = results.get(position);
        if (holder instanceof ProfileViewHolder) {
            ((ProfileViewHolder) holder).bind((Profile) item);
        } else {
            ((DataEntryViewHolder) holder).bind((DataEntry) item);
        }
    }

    @Override
    public int getItemCount() {
        return results.size();
    }

    // Profile ViewHolder
    class ProfileViewHolder extends RecyclerView.ViewHolder {

        //like TextView tvName, tvAge, etc.

        public ProfileViewHolder(@NonNull View itemView) {
            super(itemView);
            // Find sub-views, e.g. tvName, tvId, ...
        }

        public void bind(final Profile profile) {
            // Fill UI fields, e.g. tvName.setText(profile.getName());
            itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    // Go to ProfileActivity
                    Intent intent = new Intent(context, ProfileActivity.class);
                    intent.putExtra("PROFILE_ID", profile.getId());
                    context.startActivity(intent);
                }
            });
        }
    }

    // DataEntry ViewHolder
    class DataEntryViewHolder extends RecyclerView.ViewHolder {

        // like TextView tvTitle, tvSummary, ...

        public DataEntryViewHolder(@NonNull View itemView) {
            super(itemView);
            // Find sub-views
        }

        public void bind(final DataEntry dataEntry) {
            // tvTitle.setText(dataEntry.getTitle());
            // tvSummary.setText(dataEntry.getSummary());
            itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    // Go to DataEntryActivity
                    Intent intent = new Intent(context, DataEntryActivity.class);
                    intent.putExtra("DATA_ENTRY_ID", dataEntry.getId());
                    context.startActivity(intent);
                }
            });
        }
    }
}

