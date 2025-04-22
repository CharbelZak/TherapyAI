package com.example.therapyai.ui.sessions.defaultAudio;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.NoteCard;
import com.example.therapyai.ui.viewmodels.SendViewModel;

public class AddSummaryFragment extends Fragment {

    private static final String TAG = "AddSummaryFragment";
    private SendViewModel viewModel;
    private EditText etSummary;
    private Button btnSaveSummary;

    public static AddSummaryFragment newInstance() {
        return new AddSummaryFragment();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Get the Activity-scoped ViewModel
        viewModel = new ViewModelProvider(requireActivity()).get(SendViewModel.class);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_add_summary, container, false);
        etSummary = view.findViewById(R.id.etAddSummary);
        btnSaveSummary = view.findViewById(R.id.btnSaveSummary);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Pre-fill summary if it exists in ViewModel (e.g., user navigated back)
        NoteCard currentSummary = viewModel.summaryNote.getValue();
        if (currentSummary != null && currentSummary.getContent() != null) {
            etSummary.setText(currentSummary.getContent());
        }

        btnSaveSummary.setOnClickListener(v -> {
            String summaryText = etSummary.getText().toString().trim();
            if (!summaryText.isEmpty()) {
                viewModel.updateSummary(summaryText);
                // Navigation is handled by the Activity observing viewModel.isSummaryReady
            } else {
                etSummary.setError(getString(R.string.error_summary_cannot_be_empty));
                Toast.makeText(getContext(), R.string.error_summary_cannot_be_empty, Toast.LENGTH_SHORT).show();
            }
        });
    }
}