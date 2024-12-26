package com.example.therapyai;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class StatsItem {
    private String title;
    private String value;
    private int iconResourceId;

    public StatsItem(String title, String value, int iconResourceId) {
        this.title = title;
        this.value = value;
        this.iconResourceId = iconResourceId;
    }

    // Getters
    public String getTitle() { return title; }
    public String getValue() { return value; }
    public int getIconResourceId() { return iconResourceId; }
}

