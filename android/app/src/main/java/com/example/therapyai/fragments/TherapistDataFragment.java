package com.example.therapyai.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;


import com.example.therapyai.R;

public class TherapistDataFragment extends Fragment {

    private EditText searchEditText;
    private Button searchButton;
    private RecyclerView resultsRecyclerView;
    // etc.

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, 
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_therapist_data, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
//        searchEditText = view.findViewById(R.id.searchEditText);
//        searchButton = view.findViewById(R.id.searchButton);
//        resultsRecyclerView = view.findViewById(R.id.resultsRecyclerView);
//
//        searchButton.setOnClickListener(v -> {
//            String query = searchEditText.getText().toString().trim();
//            // Do a DB search for patients or sessions
//            // Update resultsRecyclerView
//        });
    }

    // In the adapter, on click of an item:
    // if it's a patient -> open ProfileActivity
    // if it's session data -> open SessionDataActivity
}
