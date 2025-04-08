package com.example.therapyai.ui.search;

import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.example.therapyai.R; // Import R
import com.example.therapyai.data.local.models.SessionDetail;
import com.example.therapyai.data.local.models.TranscriptEntry; // Needed for chart data
import com.example.therapyai.ui.viewmodels.SessionViewModel;
import com.github.mikephil.charting.charts.BarChart; // Use BarChart
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.ValueFormatter; // For X-axis labels (time)
import com.github.mikephil.charting.interfaces.datasets.IBarDataSet;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener; // For interaction
import com.github.mikephil.charting.highlight.Highlight; // For interaction
import android.graphics.Color; // For bar colors


import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


public class SessionOverviewFragment extends Fragment {

    private static final String TAG = "SessionOverviewFrag";

    private SessionViewModel sessionViewModel;
    private TextView tvPatientInfo, tvTherapistInfo, tvSessionDate, tvSummary, tvGeneralNotes;
    private BarChart barChart; // Changed from LineChart to BarChart

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Get ViewModel scoped to the Activity
        sessionViewModel = new ViewModelProvider(requireActivity()).get(SessionViewModel.class);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_session_overview, container, false); // Create this layout

        // Bind Views
        tvPatientInfo = view.findViewById(R.id.tvOverviewPatientInfo); // Use specific IDs
        tvTherapistInfo = view.findViewById(R.id.tvOverviewTherapistInfo);
        tvSessionDate = view.findViewById(R.id.tvOverviewSessionDate);
        tvSummary = view.findViewById(R.id.tvOverviewSummary);
        tvGeneralNotes = view.findViewById(R.id.tvOverviewGeneralNotes);
        barChart = view.findViewById(R.id.barChartSentiment); // Use new ID for BarChart

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        observeViewModel();
        setupChart(); // Basic chart setup
    }

    private void observeViewModel() {
        sessionViewModel.getSessionDetail().observe(getViewLifecycleOwner(), sessionDetail -> {
            if (sessionDetail != null) {
                Log.d(TAG, "Updating overview UI with session data.");
                updateUI(sessionDetail);
                updateChart(sessionDetail.getTranscriptEntries()); // Update chart with transcript data
            } else {
                // Handle null data case (e.g., show loading or error state)
                Log.d(TAG, "SessionDetail is null in observer.");
            }
        });
    }

    private void setupChart() {
        barChart.getDescription().setEnabled(false);
        barChart.setDrawGridBackground(false);
        barChart.setDrawValueAboveBar(false); // Values inside/below bars might be cleaner
        barChart.setHighlightFullBarEnabled(true); // Highlight the group of 3 bars

        // Configure X Axis (Time)
        XAxis xAxis = barChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f); // One unit per transcript entry index
        // Use a ValueFormatter to show timestamps later if needed, but indices are simpler
        xAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                // Show index for now, could map back to time later
                return String.valueOf((int) value);
            }
        });


        // Configure Y Axis (Score 0-1)
        barChart.getAxisLeft().setAxisMinimum(0f);
        barChart.getAxisLeft().setAxisMaximum(1f);
        barChart.getAxisLeft().setDrawGridLines(true); // Maybe horizontal lines are useful
        barChart.getAxisRight().setEnabled(false); // Disable right axis

        // Listener for bar clicks
        barChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(com.github.mikephil.charting.data.Entry e, Highlight h) {
                // e.getX() will be the index of the transcript entry
                int index = (int) e.getX();
                Log.d(TAG, "Bar selected at index: " + index + ", dataset index: " + h.getDataSetIndex());
                // Optional: Scroll transcript view to this index
                sessionViewModel.setTranscriptScrollPosition(index);
                // Optional: Navigate to the transcript tab
                sessionViewModel.requestNavigateToTranscript();
            }

            @Override
            public void onNothingSelected() { }
        });

        // Enable scrolling and scaling
        barChart.setDragEnabled(true);
        barChart.setScaleEnabled(true);
        barChart.setPinchZoom(true); // Allows zooming on both axes
    }


    private void updateUI(SessionDetail session) {
        tvPatientInfo.setText(getString(R.string.overview_patient_format, session.getPatientName(), session.getPatientEmail()));
        tvTherapistInfo.setText(getString(R.string.overview_therapist_format, session.getTherapistName(), session.getTherapistEmail()));
        tvSessionDate.setText(getString(R.string.overview_date_format, session.getTreatmentDate()));
        tvSummary.setText(session.getSummary());

        // Format general notes
        if (session.getGeneralNotes() != null && !session.getGeneralNotes().isEmpty()) {
            StringBuilder notesBuilder = new StringBuilder();
            for (String note : session.getGeneralNotes()) {
                notesBuilder.append("• ").append(note).append("\n");
            }
            tvGeneralNotes.setText(notesBuilder.toString().trim());
            tvGeneralNotes.setVisibility(View.VISIBLE);
        } else {
            tvGeneralNotes.setText(R.string.overview_no_general_notes);
            // Optionally hide the TextView if no notes: tvGeneralNotes.setVisibility(View.GONE);
        }
    }

    private void updateChart(List<TranscriptEntry> transcript) {
        if (transcript == null || transcript.isEmpty()) {
            barChart.clear();
            barChart.invalidate();
            Log.w(TAG, "No transcript data to display in chart.");
            return;
        }

        Log.d(TAG, "Updating chart with " + transcript.size() + " transcript entries.");

        ArrayList<BarEntry> positiveValues = new ArrayList<>();
        ArrayList<BarEntry> neutralValues = new ArrayList<>();
        ArrayList<BarEntry> negativeValues = new ArrayList<>();

        for (int i = 0; i < transcript.size(); i++) {
            TranscriptEntry entry = transcript.get(i);
            if (entry.getSentimentScore() != null) {
                // X value is the index 'i'
                positiveValues.add(new BarEntry(i, entry.getSentimentScore().getPositive()));
                neutralValues.add(new BarEntry(i, entry.getSentimentScore().getNeutral()));
                negativeValues.add(new BarEntry(i, entry.getSentimentScore().getNegative()));
            } else {
                // Add empty entries if score is missing, to keep indices aligned
                positiveValues.add(new BarEntry(i, 0f));
                neutralValues.add(new BarEntry(i, 0f));
                negativeValues.add(new BarEntry(i, 0f));
            }
        }

        BarDataSet positiveSet = new BarDataSet(positiveValues, "Positive");
        positiveSet.setColor(Color.parseColor("#4CAF50")); // Green

        BarDataSet neutralSet = new BarDataSet(neutralValues, "Neutral");
        neutralSet.setColor(Color.parseColor("#9E9E9E")); // Grey

        BarDataSet negativeSet = new BarDataSet(negativeValues, "Negative");
        negativeSet.setColor(Color.parseColor("#F44336")); // Red

        // Disable drawing values on bars
        positiveSet.setDrawValues(false);
        neutralSet.setDrawValues(false);
        negativeSet.setDrawValues(false);


        // Combine datasets
        ArrayList<IBarDataSet> dataSets = new ArrayList<>();
        dataSets.add(negativeSet); // Order matters for stacking visually if not grouped
        dataSets.add(neutralSet);
        dataSets.add(positiveSet);


        BarData data = new BarData(dataSets);

        // --- Grouping Bars ---
        // We want 3 bars *per* index (i).
        int groupCount = transcript.size();
        float groupSpace = 0.1f; // Space between groups of bars (for different sentences)
        float barSpace = 0.05f; // Space between bars within a group (neg, neu, pos)
        float barWidth = 0.25f; // Width of each individual bar (neg, neu, pos)
        // Formula: (barWidth + barSpace) * numBars + groupSpace = 1.0 (total space per group index)
        // (0.25 + 0.05) * 3 + 0.1 = 0.3 * 3 + 0.1 = 0.9 + 0.1 = 1.0. This fits.

        data.setBarWidth(barWidth);
        barChart.setData(data);

        // Position the groups correctly on the X-axis
        barChart.groupBars(0f, groupSpace, barSpace); // Start bars from index 0

        // Adjust X-axis range if needed, though it should auto-adjust
        barChart.getXAxis().setAxisMinimum(0f);
        // Make sure the axis maximum includes the last group fully
        barChart.getXAxis().setAxisMaximum(groupCount);
        barChart.getXAxis().setCenterAxisLabels(true); // Center labels between groups


        barChart.invalidate(); // Refresh chart
        // Optional: Set visible range initially
        // barChart.setVisibleXRangeMaximum(15); // Show ~15 entries initially
        // barChart.moveViewToX(0); // Start at the beginning
    }

}