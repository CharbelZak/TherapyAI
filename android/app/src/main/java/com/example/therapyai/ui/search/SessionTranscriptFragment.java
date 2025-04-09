package com.example.therapyai.ui.search;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.TranscriptEntry;
import com.example.therapyai.ui.adapters.FinalTranscriptAdapter;
import com.example.therapyai.ui.viewmodels.SessionViewModel;
import com.example.therapyai.util.SentimentChartHelper;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.listener.ChartTouchListener;
import com.github.mikephil.charting.listener.OnChartGestureListener;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener;

import java.util.ArrayList;
import java.util.List;


public class SessionTranscriptFragment extends Fragment {

    private static final String TAG = "SessionTranscriptFrag";
    private static final float TRANSCRIPT_VISIBLE_GROUPS = 6f;
    private SessionViewModel sessionViewModel;
    private RecyclerView rvTranscript;
    private FinalTranscriptAdapter transcriptAdapter;
    private BarChart barChartTranscript;
    private LinearLayoutManager layoutManager;
    private Context mContext;
    private LinearSmoothScroller smoothScroller;

    private final Handler scrollSyncHandler = new Handler(Looper.getMainLooper());
    private boolean isProgrammaticScroll = false;
    private static final int SCROLL_SYNC_DEBOUNCE_MS = 5;

    private Runnable syncChartRunnable = null;
    private Runnable syncListRunnable = null;


    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        mContext = context;
        smoothScroller = new LinearSmoothScroller(mContext) {
            @Override protected int getVerticalSnapPreference() {
                return LinearSmoothScroller.SNAP_TO_START;
            }
        };
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionViewModel = new ViewModelProvider(requireActivity()).get(SessionViewModel.class);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_session_transcript, container, false);
        rvTranscript = view.findViewById(R.id.rvTranscript);
        barChartTranscript = view.findViewById(R.id.barChartTranscript);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setupRecyclerView();
        setupChart();
        observeViewModel();
    }

    private void setupRecyclerView() {
        if (mContext == null) return;
        transcriptAdapter = new FinalTranscriptAdapter(mContext, null);
        layoutManager = new LinearLayoutManager(mContext);
        rvTranscript.setLayoutManager(layoutManager);
        rvTranscript.setAdapter(transcriptAdapter);
        rvTranscript.setItemAnimator(null);


        rvTranscript.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                if (!isProgrammaticScroll && transcriptAdapter.getItemCount() > 0) {
                    syncChartToRecyclerViewScroll();
                }
            }
        });
    }


    private void setupChart() {
        if (mContext == null) {
            Log.e(TAG, "Context is null during setupChart!");
            return;
        }
        SentimentChartHelper.setupSentimentBarChart(barChartTranscript, mContext, true, false, false);

        barChartTranscript.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(Entry e, Highlight h) {
                int index = (int) e.getX();
                Log.d(TAG, "Transcript chart bar selected at index: " + index);
                cancelScrollSync(); // Stop any pending syncs when user clicks
                isProgrammaticScroll = true;
                sessionViewModel.requestHighlight(index);
            }
            @Override public void onNothingSelected() {}
        });

        barChartTranscript.setOnChartGestureListener(new OnChartGestureListener() {
            private boolean wasDragged = false;

            @Override public void onChartGestureStart(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {
                if (lastPerformedGesture == ChartTouchListener.ChartGesture.DRAG ||
                        lastPerformedGesture == ChartTouchListener.ChartGesture.FLING ) {
                    Log.v(TAG,"ChartGesture: START " + lastPerformedGesture);
                    wasDragged = true;
                    cancelScrollSync();
                } else {
                    wasDragged = false;
                }
            }

            @Override public void onChartGestureEnd(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {
                if (wasDragged) {
                    Log.v(TAG, "ChartGesture: END " + lastPerformedGesture);
                    wasDragged = false;
                    isProgrammaticScroll = false;
                }
            }
            @Override public void onChartTranslate(MotionEvent me, float dX, float dY) {
                if (wasDragged && barChartTranscript.getData() != null) {
                    syncRecyclerViewToChartScroll(false);
                }
            }

            @Override public void onChartFling(MotionEvent me1, MotionEvent me2, float velocityX, float velocityY) {
                if (wasDragged && barChartTranscript.getData() != null) {
                    if (syncListRunnable != null) {
                        scrollSyncHandler.removeCallbacks(syncListRunnable);
                    }
                    syncListRunnable = () -> {
                        syncRecyclerViewToChartScroll(false);
                        syncListRunnable = null;
                    };
                    scrollSyncHandler.postDelayed(syncListRunnable, SCROLL_SYNC_DEBOUNCE_MS / 2);
                }
            }

            @Override public void onChartLongPressed(MotionEvent me) { wasDragged = false; }
            @Override public void onChartDoubleTapped(MotionEvent me) { wasDragged = false; }
            @Override public void onChartScale(MotionEvent me, float scaleX, float scaleY) { wasDragged = false; }
            @Override public void onChartSingleTapped(MotionEvent me) {
                wasDragged = false;
                Highlight h = barChartTranscript.getHighlightByTouchPoint(me.getX(), me.getY());
                if (h != null) {
                    int index = (int) h.getX();
                    Log.d(TAG, "Transcript chart single tapped at index: " + index);
                    cancelScrollSync();
                    isProgrammaticScroll = true;
                    sessionViewModel.requestHighlight(index);
                }
            }
        });
    }


    private void observeViewModel() {
        sessionViewModel.getSessionDetail().observe(getViewLifecycleOwner(), sessionDetail -> {
            if (sessionDetail != null && sessionDetail.getTranscriptEntries() != null) {
                Log.d(TAG, "Updating transcript UI with " + sessionDetail.getTranscriptEntries().size() + " entries.");
                List<TranscriptEntry> entries = sessionDetail.getTranscriptEntries();
                // Store current scroll state before updating data
                int firstVisible = layoutManager.findFirstVisibleItemPosition();
                View firstView = layoutManager.findViewByPosition(firstVisible);
                int topOffset = (firstView == null) ? 0 : (firstView.getTop() - rvTranscript.getPaddingTop());

                transcriptAdapter.setData(entries, sessionDetail.getTimedNotes());

                if(mContext != null) {
                    SentimentChartHelper.updateSentimentBarChartData(barChartTranscript, entries, mContext);
                }

                if (firstVisible != RecyclerView.NO_POSITION && firstVisible < transcriptAdapter.getItemCount()) {
                    layoutManager.scrollToPositionWithOffset(firstVisible, topOffset);
                }


                if (barChartTranscript != null && entries != null && !entries.isEmpty()) {
                    barChartTranscript.post(() -> {
                        if(barChartTranscript != null) {
                            SentimentChartHelper.applyInitialZoom(barChartTranscript, TRANSCRIPT_VISIBLE_GROUPS);
                        }
                    });
                } else if (barChartTranscript != null) {
                    barChartTranscript.fitScreen();
                }
            } else {
                Log.d(TAG, "Transcript data is null or empty. Clearing UI and chart.");
                transcriptAdapter.setData(new ArrayList<>(), new ArrayList<>());
                if (mContext != null && barChartTranscript != null) {
                    SentimentChartHelper.updateSentimentBarChartData(barChartTranscript, null, mContext);
                    barChartTranscript.fitScreen();
                }
            }
        });

        sessionViewModel.getHighlightRequest().observe(getViewLifecycleOwner(), event -> {
            Integer indexToHighlight = event.getContentIfNotHandled();
            if (indexToHighlight != null && indexToHighlight >= 0) {
                Log.d(TAG, "Highlight requested for index: " + indexToHighlight);

                cancelScrollSync();
                isProgrammaticScroll = true;

                scrollToTranscriptIndex(indexToHighlight, true);

                if (transcriptAdapter != null) {
                    transcriptAdapter.setHighlightPosition(indexToHighlight);
                }

                if (barChartTranscript != null && barChartTranscript.getData() != null) {
                    if (indexToHighlight < barChartTranscript.getBarData().getEntryCount()) {
                        barChartTranscript.highlightValue(indexToHighlight, 0, false);
                    } else {
                        barChartTranscript.highlightValue(null);
                    }
                }

                if (barChartTranscript != null && barChartTranscript.getData() != null && indexToHighlight < barChartTranscript.getBarData().getEntryCount()) {
                    barChartTranscript.post(() -> { // Post to run after potential layout
                        if (barChartTranscript != null) {
                            barChartTranscript.centerViewToAnimated(indexToHighlight, 0f, YAxis.AxisDependency.LEFT, 500);
                        }
                    });
                } else {
                    isProgrammaticScroll = false;
                }
            }
        });
    }

    /** Scrolls RecyclerView to the target index. Sets isProgrammaticScroll flag. */
    private void scrollToTranscriptIndex(int index, boolean smooth) {
        if (layoutManager == null || transcriptAdapter == null || index < 0 || index >= transcriptAdapter.getItemCount()) {
            Log.w(TAG, "Cannot scroll list, invalid index or adapter/layoutManager null. Index: " + index);
            isProgrammaticScroll = false; // Reset flag if scroll fails
            return;
        }
        Log.v(TAG, "Scrolling list to index: " + index + ", Smooth: " + smooth + ", Programmatic: true");

        isProgrammaticScroll = true; // Set flag before initiating scroll

        if (index == 0) {
            if (smooth) {
                rvTranscript.smoothScrollToPosition(0);
            } else {
                rvTranscript.scrollToPosition(0);
            }

            barChartTranscript.post(() -> {
                if (barChartTranscript != null) {
                    barChartTranscript.moveViewToX(-0.25f);
                    barChartTranscript.invalidate();
                }
            });
            return;
        }

        if (smooth) {
            smoothScroller.setTargetPosition(index);
            layoutManager.startSmoothScroll(smoothScroller);
        } else {
            int offset = rvTranscript.getPaddingTop();
            layoutManager.scrollToPositionWithOffset(index, offset);
            scrollSyncHandler.postDelayed(() -> isProgrammaticScroll = false, 100);
        }
    }

    /** Moves the chart view horizontally based on the list's current visible items. (Debounced) */
    private void syncChartToRecyclerViewScroll() {
        if (barChartTranscript == null || layoutManager == null || transcriptAdapter == null || transcriptAdapter.getItemCount() == 0 || barChartTranscript.getData() == null) return;
        int firstVisible = layoutManager.findFirstVisibleItemPosition();
        int lastVisible = layoutManager.findLastVisibleItemPosition();

        if (firstVisible != RecyclerView.NO_POSITION && lastVisible != RecyclerView.NO_POSITION) {
            float centerIndex;

            if (firstVisible == 0) {
                View firstView = layoutManager.findViewByPosition(0);
                if (firstView != null && firstView.getTop() >= rvTranscript.getPaddingTop() - 5) {
                    centerIndex = -0.25f;
                    Log.v(TAG, "At top of list, forcing chart to leftmost position");
                } else {
                    centerIndex = 0.25f;
                }
            } else {
                centerIndex = firstVisible + (lastVisible - firstVisible) / 2.0f;
            }

            barChartTranscript.moveViewToAnimated(centerIndex, 0f, YAxis.AxisDependency.LEFT, 200);
        }
    }

    /** Scrolls the RecyclerView based on the chart's current visible range. (Debounced) */
    private void syncRecyclerViewToChartScroll(boolean smooth) {
        if (rvTranscript == null || barChartTranscript == null || barChartTranscript.getData() == null || layoutManager == null) return;

        float lowestVisibleX = barChartTranscript.getLowestVisibleX();
        float highestVisibleX = barChartTranscript.getHighestVisibleX();
        float centerIndexFloat = lowestVisibleX + (highestVisibleX - lowestVisibleX) / 2f;
        int centerIndex = Math.round(centerIndexFloat);

        int adapterCount = transcriptAdapter.getItemCount();
        if (adapterCount > 0) {
            centerIndex = Math.max(0, Math.min(centerIndex, adapterCount - 1));

            Log.v(TAG, "SyncList: Chart scrolled (lowX:" + String.format("%.1f", lowestVisibleX) + ", highX:" + String.format("%.1f", highestVisibleX) + "), scrolling list to index: " + centerIndex + " (Smooth: "+smooth+")");

            if (!isProgrammaticScroll) {
                scrollToTranscriptIndex(centerIndex, smooth);
            } else {
            }
        }
    }

    /** Cancels any pending scroll synchronization runnables. */
    private void cancelScrollSync() {
        if (syncChartRunnable != null) {
            scrollSyncHandler.removeCallbacks(syncChartRunnable);
            syncChartRunnable = null;
        }
        if (syncListRunnable != null) {
            scrollSyncHandler.removeCallbacks(syncListRunnable);
            syncListRunnable = null;
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        cancelScrollSync();
    }

    @Override
    public void onDetach() {
        super.onDetach();
        mContext = null;
        cancelScrollSync();
    }
}
