package com.example.therapyai.ui.search;


import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.example.therapyai.R; // Import R
import com.example.therapyai.ui.adapters.FinalTranscriptAdapter;
import com.example.therapyai.ui.viewmodels.SessionViewModel;
import com.github.mikephil.charting.charts.BarChart; // Include chart here too
// Import chart setup classes if needed (reuse logic from Overview)
import com.example.therapyai.data.local.models.TranscriptEntry;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.github.mikephil.charting.interfaces.datasets.IBarDataSet;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener;
import com.github.mikephil.charting.highlight.Highlight;
import android.graphics.Color;
import com.github.mikephil.charting.listener.OnChartGestureListener; // For scrolling sync
import com.github.mikephil.charting.listener.ChartTouchListener;
import android.view.MotionEvent;


import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


public class SessionTranscriptFragment extends Fragment {

    private static final String TAG = "SessionTranscriptFrag";

    private SessionViewModel sessionViewModel;
    private RecyclerView rvTranscript;
    private FinalTranscriptAdapter transcriptAdapter;
    private BarChart barChartTranscript; // Chart specific to this fragment
    private LinearLayoutManager layoutManager;

    private boolean isChartScrolling = false; // Flags to prevent scroll loops
    private boolean isListScrolling = false;


    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionViewModel = new ViewModelProvider(requireActivity()).get(SessionViewModel.class);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_session_transcript, container, false); // Create this layout

        rvTranscript = view.findViewById(R.id.rvTranscript);
        barChartTranscript = view.findViewById(R.id.barChartTranscript); // Use ID from this fragment's layout

        setupRecyclerView();
        setupChart(); // Setup chart appearance and basic listeners

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        observeViewModel();
    }

    private void setupRecyclerView() {
        transcriptAdapter = new FinalTranscriptAdapter(requireContext(), null); //
        layoutManager = new LinearLayoutManager(requireContext());
        rvTranscript.setLayoutManager(layoutManager);
        rvTranscript.setAdapter(transcriptAdapter);

        // Listener for RecyclerView scroll to potentially update chart position
        rvTranscript.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                if (isListScrolling) { // Only react if scroll initiated by user list drag
                    int firstVisibleItemPosition = layoutManager.findFirstVisibleItemPosition();
                    // Update chart view based on the visible list item index
                    if (firstVisibleItemPosition != RecyclerView.NO_POSITION) {
                        // Center chart view around this index
                        float chartX = firstVisibleItemPosition + barChartTranscript.getVisibleXRange() / 2f; // Center view
                        // barChartTranscript.centerViewTo(chartX, 0f, YAxis.AxisDependency.LEFT);
                        // Or just move the start:
                        barChartTranscript.moveViewToX(firstVisibleItemPosition);
                        Log.d(TAG, "List scrolled, moving chart view to X: " + firstVisibleItemPosition);
                    }
                }
            }
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                super.onScrollStateChanged(recyclerView, newState);
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    isListScrolling = true; // User started dragging the list
                    isChartScrolling = false; // Reset chart flag
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    isListScrolling = false; // User stopped dragging
                }
            }
        });
    }

    private void setupChart() {
        // --- Basic Appearance (similar to Overview) ---
        barChartTranscript.getDescription().setEnabled(false);
        barChartTranscript.setDrawGridBackground(false);
        barChartTranscript.setDrawValueAboveBar(false);
        barChartTranscript.getLegend().setEnabled(false); // Hide legend here, takes up space
        barChartTranscript.setHighlightFullBarEnabled(true);


        // --- Axes Configuration ---
        XAxis xAxis = barChartTranscript.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);
        // Simpler X-axis labels for this view, maybe just indices or hide them
        xAxis.setDrawLabels(true); // Keep labels for reference maybe
        xAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                return String.valueOf((int) value); // Show index
            }
        });


        barChartTranscript.getAxisLeft().setAxisMinimum(0f);
        barChartTranscript.getAxisLeft().setAxisMaximum(1f);
        barChartTranscript.getAxisLeft().setDrawLabels(false); // Hide Y-axis labels to save space
        barChartTranscript.getAxisLeft().setDrawGridLines(false);
        barChartTranscript.getAxisRight().setEnabled(false);

        // --- Interaction and Scrolling Sync ---
        barChartTranscript.setScaleYEnabled(false); // Disable Y scaling, only scroll X
        barChartTranscript.setDragEnabled(true);
        barChartTranscript.setScaleEnabled(true); // Allow X scaling/zoom
        barChartTranscript.setPinchZoom(true);


        // Listener for bar clicks -> scroll list
        barChartTranscript.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(com.github.mikephil.charting.data.Entry e, Highlight h) {
                int index = (int) e.getX();
                Log.d(TAG, "Chart bar selected at index: " + index + ", scrolling list.");
                // Scroll RecyclerView to this position
                scrollToTranscriptIndex(index);
                // Update ViewModel position if needed for other listeners
                // sessionViewModel.setTranscriptScrollPosition(index);
            }
            @Override
            public void onNothingSelected() {}
        });

        // Listener for chart scroll/drag -> potentially update list (less common use case)
        barChartTranscript.setOnChartGestureListener(new OnChartGestureListener() {
            @Override public void onChartGestureStart(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {
                if (lastPerformedGesture == ChartTouchListener.ChartGesture.DRAG) {
                    isChartScrolling = true; // User started dragging chart
                    isListScrolling = false; // Reset list flag
                }
            }
            @Override public void onChartGestureEnd(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {
                if (lastPerformedGesture == ChartTouchListener.ChartGesture.DRAG) {
                    isChartScrolling = false; // User stopped dragging chart
                }
            }
            @Override public void onChartLongPressed(MotionEvent me) {}
            @Override public void onChartDoubleTapped(MotionEvent me) {}
            @Override public void onChartSingleTapped(MotionEvent me) {
                // Handle single tap like value selected if needed
                Highlight h = barChartTranscript.getHighlightByTouchPoint(me.getX(), me.getY());
                if (h != null) {
                    int index = (int) h.getX();
                    scrollToTranscriptIndex(index);
                }
            }
            @Override public void onChartFling(MotionEvent me1, MotionEvent me2, float velocityX, float velocityY) {}
            @Override public void onChartScale(MotionEvent me, float scaleX, float scaleY) {}

            @Override public void onChartTranslate(MotionEvent me, float dX, float dY) {
                // This is called during drag
                if (isChartScrolling) {
                    // Update list based on the *center* of the visible chart range
                    float lowestVisibleX = barChartTranscript.getLowestVisibleX();
                    float highestVisibleX = barChartTranscript.getHighestVisibleX();
                    int centerIndex = (int) ((lowestVisibleX + highestVisibleX) / 2f);

                    // Smooth scroll list to center index (or just regular scroll)
                    scrollToTranscriptIndex(centerIndex);
                    Log.d(TAG, "Chart translated, scrolling list to index: " + centerIndex);
                }
            }
        });
    }

    // Helper method to scroll RecyclerView
    private void scrollToTranscriptIndex(int index) {
        if (layoutManager != null && index >= 0 && index < transcriptAdapter.getItemCount()) {
            // Prevent triggering the list's scroll listener reacting back to the chart
            isListScrolling = false;
            // isChartScrolling = false; // Might need this depending on interaction flow

            // layoutManager.scrollToPosition(index); // Jumps directly
            layoutManager.scrollToPositionWithOffset(index, 20); // Scrolls with some offset from top
            // Or use smoothScrollToPosition for animation
            // rvTranscript.smoothScrollToPosition(index);
        }
    }


    private void observeViewModel() {
        sessionViewModel.getSessionDetail().observe(getViewLifecycleOwner(), sessionDetail -> {
            if (sessionDetail != null && sessionDetail.getTranscriptEntries() != null) {
                Log.d(TAG, "Updating transcript UI with " + sessionDetail.getTranscriptEntries().size() + " entries.");
                transcriptAdapter.setData(sessionDetail.getTranscriptEntries(), sessionDetail.getTimedNotes());
                updateChart(sessionDetail.getTranscriptEntries()); // Update chart data
            } else {
                Log.d(TAG, "Transcript data is null or empty.");
                transcriptAdapter.setData(new ArrayList<>(), new ArrayList<>()); // Clear list
                barChartTranscript.clear(); // Clear chart
                barChartTranscript.invalidate();
            }
        });

        // Observe scroll position changes triggered by Overview fragment or other sources
        sessionViewModel.getTranscriptScrollPosition().observe(getViewLifecycleOwner(), index -> {
            if (index != null) {
                Log.d(TAG, "Scroll position update received: " + index + ". Scrolling list.");
                scrollToTranscriptIndex(index);
                // Optional: Highlight the corresponding bar in this chart?
                // barChartTranscript.highlightValue(index, 0); // Highlight first dataset (e.g., negative) at index
            }
        });
    }

    // Re-implement chart update logic (can be refactored into a shared Util class)
    private void updateChart(List<TranscriptEntry> transcript) {
        if (transcript == null || transcript.isEmpty()) {
            barChartTranscript.clear();
            barChartTranscript.invalidate();
            return;
        }

        ArrayList<BarEntry> positiveValues = new ArrayList<>();
        ArrayList<BarEntry> neutralValues = new ArrayList<>();
        ArrayList<BarEntry> negativeValues = new ArrayList<>();

        for (int i = 0; i < transcript.size(); i++) {
            TranscriptEntry entry = transcript.get(i);
            if (entry.getSentimentScore() != null) {
                positiveValues.add(new BarEntry(i, entry.getSentimentScore().getPositive()));
                neutralValues.add(new BarEntry(i, entry.getSentimentScore().getNeutral()));
                negativeValues.add(new BarEntry(i, entry.getSentimentScore().getNegative()));
            } else {
                positiveValues.add(new BarEntry(i, 0f));
                neutralValues.add(new BarEntry(i, 0f));
                negativeValues.add(new BarEntry(i, 0f));
            }
        }

        // Use existing BarData if possible, just update values? No, create new sets.
        BarDataSet positiveSet = new BarDataSet(positiveValues, "Positive");
        positiveSet.setColor(Color.parseColor("#4CAF50"));
        positiveSet.setDrawValues(false);

        BarDataSet neutralSet = new BarDataSet(neutralValues, "Neutral");
        neutralSet.setColor(Color.parseColor("#9E9E9E"));
        neutralSet.setDrawValues(false);

        BarDataSet negativeSet = new BarDataSet(negativeValues, "Negative");
        negativeSet.setColor(Color.parseColor("#F44336"));
        negativeSet.setDrawValues(false);

        ArrayList<IBarDataSet> dataSets = new ArrayList<>();
        dataSets.add(negativeSet);
        dataSets.add(neutralSet);
        dataSets.add(positiveSet);

        BarData data = new BarData(dataSets);

        // --- Grouping (Same as Overview) ---
        int groupCount = transcript.size();
        float groupSpace = 0.1f;
        float barSpace = 0.05f;
        float barWidth = 0.25f;
        data.setBarWidth(barWidth);

        barChartTranscript.setData(data);
        barChartTranscript.groupBars(0f, groupSpace, barSpace);

        // Adjust X range
        barChartTranscript.getXAxis().setAxisMinimum(-0.5f); // Start slightly before first bar group
        barChartTranscript.getXAxis().setAxisMaximum(groupCount - 0.5f); // End slightly after last bar group


        // Crucially, set the maximum scale factor to control zoom level
        // Calculate max zoom based on desired minimum number of visible bars
        float minVisibleBars = 5; // Allow zooming in until only 5 groups are visible
        float maxScaleX = (float)groupCount / minVisibleBars;
        barChartTranscript.getViewPortHandler().setMaximumScaleX(maxScaleX);

        barChartTranscript.invalidate(); // Refresh chart

        // Optional: Set initial visible range (e.g., show first 10-15 entries)
        float initialVisibleRange = 15f;
        barChartTranscript.setVisibleXRangeMaximum(initialVisibleRange);
        barChartTranscript.moveViewToX(0); // Start at the beginning
    }


}