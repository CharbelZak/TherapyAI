package com.example.therapyai.ui.search;


import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.SearchItem;

import java.util.ArrayList;
import java.util.List;

public class SearchAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VT_HEADER_PROFILES = SearchItem.TYPE_HEADER_PROFILES;
    private static final int VT_PROFILE_ITEM    = SearchItem.TYPE_PROFILE;
    private static final int VT_HEADER_SESSIONS = SearchItem.TYPE_HEADER_SESSIONS;
    private static final int VT_SESSION_ITEM    = SearchItem.TYPE_SESSION;

    private List<SearchItem> items;
    private Context context;

    // Click callback interface
    public interface OnItemClickListener {
        void onProfileClick(Profile profile);
        void onSessionClick(DataEntry dataEntry);
    }

    private OnItemClickListener listener;

    public SearchAdapter(Context context, OnItemClickListener listener) {
        this.context = context;
        this.listener = listener;
        this.items = new ArrayList<>();
    }

    public void setItems(List<SearchItem> newItems) {
        this.items = newItems;
        notifyDataSetChanged();
    }

    public void updateItem(int position, SearchItem updatedItem) {
        if (position >= 0 && position < items.size()) {
            items.set(position, updatedItem);
            notifyItemChanged(position);
        }
    }

    // Or you can do partial inserts, etc.

    @Override
    public int getItemViewType(int position) {
        return items.get(position).getViewType();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    // Create the correct ViewHolder
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        switch (viewType) {
            case VT_HEADER_PROFILES:
            case VT_HEADER_SESSIONS: {
                View view = LayoutInflater.from(context)
                        .inflate(R.layout.item_section_header, parent, false);
                return new HeaderViewHolder(view);
            }
            case VT_PROFILE_ITEM: {
                View view = LayoutInflater.from(context)
                        .inflate(R.layout.item_profile_search, parent, false);
                return new ProfileViewHolder(view);
            }
            case VT_SESSION_ITEM: {
                View view = LayoutInflater.from(context)
                        .inflate(R.layout.item_data_search, parent, false);
                return new SessionViewHolder(view);
            }
            default:
                throw new IllegalArgumentException("Unknown viewType: " + viewType);
        }
    }

    // Bind data
    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        SearchItem item = items.get(position);
        int vt = item.getViewType();

        switch (vt) {
            case VT_HEADER_PROFILES:
            case VT_HEADER_SESSIONS: {
                HeaderViewHolder vh = (HeaderViewHolder) holder;
                // Suppose item.getHeaderTitle() = "Profiles" or "Sessions"
                vh.tvHeaderTitle.setText(item.getHeaderTitle());
                // Show/hide progress bar
                if (item.isShowProgress()) {
                    vh.pbHeader.setVisibility(View.VISIBLE);
                } else {
                    vh.pbHeader.setVisibility(View.GONE);
                }
                break;
            }
            case VT_PROFILE_ITEM: {
                ProfileViewHolder vh = (ProfileViewHolder) holder;
                Profile p = item.getProfile();
                if (p != null) {
                    vh.tvProfileName.setText(p.getName());
                    vh.tvProfileId.setText(p.getId());
                    // etc.

                    vh.itemView.setOnClickListener(v -> {
                        if (listener != null) {
                            listener.onProfileClick(p);
                        }
                    });
                }
                break;
            }
            case VT_SESSION_ITEM: {
                SessionViewHolder vh = (SessionViewHolder) holder;
                DataEntry d = item.getDataEntry();
                if (d != null) {
                    // Bind your fields
                    vh.tvSessionName.setText(d.getTitle());
                    vh.tvSessionDate.setText(d.getDate());
                    vh.tvEntryName.setText(d.getName());
                    vh.tvEntryId.setText(d.getId());

                    vh.itemView.setOnClickListener(v -> {
                        if (listener != null) {
                            listener.onSessionClick(d);
                        }
                    });
                }
                break;
            }
        }
    }

    // -----------------------------
    // ViewHolders
    // -----------------------------
    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        TextView tvHeaderTitle;
        ProgressBar pbHeader;

        public HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            tvHeaderTitle = itemView.findViewById(R.id.tvHeaderTitle);
            pbHeader = itemView.findViewById(R.id.pbHeader);
        }
    }

    static class ProfileViewHolder extends RecyclerView.ViewHolder {
        ImageView ivProfilePicture;
        TextView tvProfileName, tvProfileId, tvField1, tvField2, tvField3;

        public ProfileViewHolder(@NonNull View itemView) {
            super(itemView);
            ivProfilePicture = itemView.findViewById(R.id.ivProfilePicture);
            tvProfileName = itemView.findViewById(R.id.tvProfileName);
            tvProfileId = itemView.findViewById(R.id.tvProfileId);
            tvField1 = itemView.findViewById(R.id.tvField1);
            tvField2 = itemView.findViewById(R.id.tvField2);
            tvField3 = itemView.findViewById(R.id.tvField3);
        }
    }

    static class SessionViewHolder extends RecyclerView.ViewHolder {
        TextView tvSessionName, tvSessionDate, tvEntryName, tvEntryId, tvField1, tvField2;

        public SessionViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSessionName = itemView.findViewById(R.id.tvSessionName);
            tvSessionDate = itemView.findViewById(R.id.tvSessionDate);
            tvEntryName = itemView.findViewById(R.id.tvEntryName);
            tvEntryId = itemView.findViewById(R.id.tvEntryId);
            tvField1 = itemView.findViewById(R.id.tvField1);
            tvField2 = itemView.findViewById(R.id.tvField2);
        }
    }
}

