package com.example.therapyai.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

// Import local models
import com.bumptech.glide.Glide;
import com.example.therapyai.R; // Make sure R is imported correctly
import com.example.therapyai.data.local.models.Profile;
import com.example.therapyai.data.local.models.SessionSummary; // Use SessionSummary
import com.example.therapyai.data.local.models.SearchItem;

import java.util.ArrayList;
import java.util.List;

// Uses SearchItem to display headers, profiles, or session summaries
public class SearchAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    // View types defined in SearchItem
    private static final int VT_HEADER_PROFILES = SearchItem.TYPE_HEADER_PROFILES;
    private static final int VT_PROFILE_ITEM    = SearchItem.TYPE_PROFILE;
    private static final int VT_HEADER_SESSIONS = SearchItem.TYPE_HEADER_SESSIONS;
    private static final int VT_SESSION_SUMMARY_ITEM = SearchItem.TYPE_SESSION_SUMMARY; // Use new type

    private List<SearchItem> items = new ArrayList<>(); // Initialize to avoid nulls
    private final Context context;
    private final OnItemClickListener listener;

    public interface OnItemClickListener {
        void onProfileClick(Profile profile);
        void onSessionClick(SessionSummary sessionSummary); // Use SessionSummary
    }

    public SearchAdapter(Context context, OnItemClickListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setItems(List<SearchItem> newItems) {
        this.items = (newItems != null) ? newItems : new ArrayList<>(); // Handle null input
        notifyDataSetChanged(); // Consider DiffUtil for better performance
    }

    // updateItem method can remain the same

    @Override
    public int getItemViewType(int position) {
        return items.get(position).getViewType();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(context);
        switch (viewType) {
            case VT_HEADER_PROFILES:
            case VT_HEADER_SESSIONS: {
                View view = inflater.inflate(R.layout.item_section_header, parent, false);
                return new HeaderViewHolder(view);
            }
            case VT_PROFILE_ITEM: {
                View view = inflater.inflate(R.layout.item_profile_search, parent, false); // Use existing layout
                return new ProfileViewHolder(view);
            }
            case VT_SESSION_SUMMARY_ITEM: { // Use new type
                // Use a layout specific for session summary (might be item_data_search or a new one)
                View view = inflater.inflate(R.layout.item_session_summary_search, parent, false); // RENAME/CREATE this layout
                return new SessionSummaryViewHolder(view); // Use new ViewHolder
            }
            default:
                // Provide a default fallback or throw error
                throw new IllegalArgumentException("Unknown viewType in SearchAdapter: " + viewType);
                // Or return a simple empty ViewHolder:
                // View emptyView = new View(parent.getContext());
                // return new RecyclerView.ViewHolder(emptyView) {};
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        SearchItem item = items.get(position);

        switch (item.getViewType()) {
            case VT_HEADER_PROFILES:
            case VT_HEADER_SESSIONS:
                ((HeaderViewHolder) holder).bind(item);
                break;
            case VT_PROFILE_ITEM:
                Profile profile = item.getProfile();
                if (profile != null) {
                    ((ProfileViewHolder) holder).bind(profile, listener);
                }
                break;
            case VT_SESSION_SUMMARY_ITEM: // Use new type
                SessionSummary summary = item.getSessionSummary(); // Use new getter
                if (summary != null) {
                    ((SessionSummaryViewHolder) holder).bind(summary, listener); // Use new ViewHolder/bind
                }
                break;
        }
    }

    // --- ViewHolders ---

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        TextView tvHeaderTitle;
        ProgressBar pbHeader;

        HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            tvHeaderTitle = itemView.findViewById(R.id.tvHeaderTitle);
            pbHeader = itemView.findViewById(R.id.pbHeader);
        }

        void bind(SearchItem item) {
            tvHeaderTitle.setText(item.getHeaderTitle());
            pbHeader.setVisibility(item.isShowProgress() ? View.VISIBLE : View.GONE);
        }
    }

    static class ProfileViewHolder extends RecyclerView.ViewHolder {
        ImageView ivProfilePicture;
        TextView tvProfileName, tvProfileId, tvProfileAge; // Assuming XML has these IDs
        // Remove tvField1, tvField2 etc. if not used, or map them

        ProfileViewHolder(@NonNull View itemView) {
            super(itemView);
            ivProfilePicture = itemView.findViewById(R.id.ivProfilePicture); // Match XML IDs
            tvProfileName = itemView.findViewById(R.id.tvProfileName);
            tvProfileId = itemView.findViewById(R.id.tvProfileId);
            tvProfileAge = itemView.findViewById(R.id.tvProfileAgeValue); // Example ID from item_profile_search.xml
        }

        void bind(Profile profile, OnItemClickListener listener) {
            tvProfileName.setText(profile.getName());
            tvProfileId.setText(profile.getId());
            tvProfileAge.setText(String.valueOf(profile.getAge()));
            int placeholderDrawable = R.drawable.baseline_account_circle_24; // placeholder
            int errorDrawable = R.drawable.baseline_account_circle_24; // Drawable if load fails
            Glide.with(itemView.getContext())
                    .load(profile.getPictureUrl())
                    .placeholder(placeholderDrawable)
                    .error(errorDrawable)
                    .fallback(placeholderDrawable)
                    .circleCrop()
                    .into(ivProfilePicture);


            itemView.setOnClickListener(v -> listener.onProfileClick(profile));
        }
    }

    // NEW ViewHolder for Session Summary
    static class SessionSummaryViewHolder extends RecyclerView.ViewHolder {
        TextView tvSessionTitle, tvSessionDate, tvSessionDescription; // Match your item_session_summary_search.xml IDs

        SessionSummaryViewHolder(@NonNull View itemView) {
            super(itemView);
            // Find views by ID from R.layout.item_session_summary_search
            tvSessionTitle = itemView.findViewById(R.id.tvSessionTitle); // Example ID
            tvSessionDate = itemView.findViewById(R.id.tvSessionDate); // Example ID
            tvSessionDescription = itemView.findViewById(R.id.tvSessionDescription); // Example ID
        }

        void bind(SessionSummary summary, OnItemClickListener listener) {
            tvSessionTitle.setText(summary.getTitle());
            tvSessionDate.setText(summary.getDate()); // Format date if needed
            tvSessionDescription.setText(summary.getDescriptionPreview());
            itemView.setOnClickListener(v -> listener.onSessionClick(summary));
        }
    }
//    static class SessionViewHolder extends RecyclerView.ViewHolder {
//        TextView tvSessionName, tvSessionDate, tvEntryName, tvEntryId, tvField1, tvField2;
//
//        public SessionViewHolder(@NonNull View itemView) {
//            super(itemView);
//            tvSessionName = itemView.findViewById(R.id.tvSessionName);
//            tvSessionDate = itemView.findViewById(R.id.tvSessionDate);
//            tvEntryName = itemView.findViewById(R.id.tvEntryName);
//            tvEntryId = itemView.findViewById(R.id.tvEntryId);
//            tvField1 = itemView.findViewById(R.id.tvField1);
//            tvField2 = itemView.findViewById(R.id.tvField2);
//        }
//    }
}