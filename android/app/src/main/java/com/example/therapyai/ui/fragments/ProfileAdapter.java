package com.example.therapyai.ui.fragments;


import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;

import java.util.ArrayList;
import java.util.List;


public class ProfileAdapter extends RecyclerView.Adapter<ProfileAdapter.ProfileViewHolder> {
    private List<Profile> profileItems;
    private List<Profile> allProfileItems;
    private Context context;

    public interface OnEntryInteractionListener {
        void onProfileClick(int position);
    }

    private OnEntryInteractionListener listener;

    public ProfileAdapter(Context context, OnEntryInteractionListener listener) {
        this.context = context;
        this.profileItems = new ArrayList<>();
        this.allProfileItems = new ArrayList<>();
    }

    @NonNull
    @Override
    public ProfileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_profile_search, parent, false);
        return new ProfileViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ProfileViewHolder holder, int position) {
        Profile item = profileItems.get(position);
        holder.tvProfileName.setText(item.getName());
        holder.tvProfileId.setText(item.getId());


        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onProfileClick(position);
            }
        });

        // TODO: Load profile picture using Glide or similar library
//        Glide.with(context)
//                .load(item.getPictureUrl())
//                .placeholder(R.drawable.default_profile_picture)
//                .into(holder.ivProfilePicture);
    }

    @Override
    public int getItemCount() {
        return profileItems.size();
    }

    public void setProfiles(List<Profile> profileItems) {
        this.profileItems = profileItems;
        this.allProfileItems = new ArrayList<>(profileItems);
        notifyDataSetChanged();
    }

    public List<Profile> getProfiles() {
        return profileItems;
    }

    public void quary(String query) { // implement cloud api logic
        notifyDataSetChanged();
    }

    static class ProfileViewHolder extends RecyclerView.ViewHolder {
        ImageView ivProfilePicture;
        TextView tvProfileName;
        TextView tvProfileId;
        TextView tvField1;
        TextView tvField2;
        TextView tvField3;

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
}
