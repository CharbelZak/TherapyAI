package com.example.therapyai.util;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.util.Log;
import android.util.TypedValue;
import android.view.ViewGroup;

import androidx.annotation.ColorInt;


import com.example.therapyai.R;
import com.example.therapyai.data.local.models.TranscriptEntry;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.github.mikephil.charting.interfaces.datasets.IBarDataSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SentimentChartHelper {

    private static final String TAG = "SentimentChartHelper";

    private static final int NUM_BARS_PER_GROUP = 3;
    private static final float GROUP_SPACE = 0.10f;
    private static final float BAR_SPACE = 0.05f;
    private static final float BAR_WIDTH = 0.25f;

    private static final float CHART_RIGHT_OFFSET_DP = 16f;

    public static void setupSentimentBarChart(BarChart chart, Context context, boolean showXLabels, boolean showYLabels, boolean showLegend) {
        if (chart == null || context == null) return;

        TypedValue typedValue = new TypedValue();
        Resources.Theme theme = context.getTheme();
        theme.resolveAttribute(R.attr.colorOnPrimaryBackground, typedValue, true);
        @ColorInt int textColor = typedValue.data;

        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setDrawValueAboveBar(false);
        chart.getLegend().setEnabled(showLegend);
        chart.setHighlightFullBarEnabled(false);

        // --- Interaction ---
        chart.setDragEnabled(true);
        chart.setScaleEnabled(false);
        chart.setPinchZoom(false);
        chart.setDoubleTapToZoomEnabled(false);
        chart.setScaleXEnabled(false);
        chart.setScaleYEnabled(false);

        // --- X Axis ---
        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);
        xAxis.setGranularityEnabled(true);
        xAxis.setTextColor(textColor);
        xAxis.setCenterAxisLabels(true);
        xAxis.setAvoidFirstLastClipping(true);
        xAxis.setDrawLabels(showXLabels);

        // --- Left Y Axis ---
        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setAxisMinimum(0f);
        leftAxis.setAxisMaximum(1f);
        leftAxis.setLabelCount(showYLabels ? 6 : 3, true);
        leftAxis.setDrawLabels(showYLabels);
        leftAxis.setDrawGridLines(showYLabels);
        leftAxis.setDrawAxisLine(showYLabels);
        leftAxis.setTextColor(textColor);
        leftAxis.setPosition(YAxis.YAxisLabelPosition.OUTSIDE_CHART);

        // --- Right Y Axis ---
        chart.getAxisRight().setEnabled(false);

        // Improve padding to prevent edge clipping
        float density = context.getResources().getDisplayMetrics().density;
        float leftOffsetPx = 8f * density;  // Add left padding
        float rightOffsetPx = 24f * density; // Increase right padding (from 16dp to 24dp)
        float bottomPadding = showXLabels ? 25f * density : 5f * density;
        float topPadding = showLegend ? 25f * density : 10f * density;
        chart.setExtraOffsets(leftOffsetPx, 0f, rightOffsetPx, 0f);

        // Fix axis centering
        xAxis.setCenterAxisLabels(true);
        xAxis.setAvoidFirstLastClipping(true);

        chart.setNoDataText("Loading sentiment data...");

        chart.setViewPortOffsets(15f, topPadding, 15f, bottomPadding); // Left, top, right, bottom

        // Ensure legend doesn't take up too much space if shown
        if (showLegend) {
            chart.getLegend().setEnabled(true);
            chart.getLegend().setVerticalAlignment(Legend.LegendVerticalAlignment.TOP);
            chart.getLegend().setHorizontalAlignment(Legend.LegendHorizontalAlignment.RIGHT);
            chart.getLegend().setOrientation(Legend.LegendOrientation.HORIZONTAL);
            chart.getLegend().setDrawInside(true);
            chart.getLegend().setTextSize(10f);
            chart.getLegend().setXOffset(10f);
            chart.getLegend().setYOffset(10f);
            chart.getLegend().setWordWrapEnabled(true);
            chart.getLegend().setMaxSizePercent(0.7f);
            chart.getLegend().setTextColor(textColor);
        } else {
            chart.getLegend().setEnabled(false);
        }

        // Reduce X-axis label size to save space
        xAxis.setTextSize(10f);

        ViewGroup.LayoutParams params = chart.getLayoutParams();
        if (params != null) {
            params.width = ViewGroup.LayoutParams.MATCH_PARENT;
            chart.setLayoutParams(params);
        }
    }

    public static void updateSentimentBarChartData(BarChart chart, List<TranscriptEntry> transcript, Context context) {
        if (chart == null || context == null) return;
        if (transcript == null || transcript.isEmpty()) {
            chart.clear();
            chart.setNoDataText("No transcript data available.");
            chart.getXAxis().setValueFormatter(null);
            chart.notifyDataSetChanged();
            chart.invalidate();
            return;
        }

        Log.d(TAG, "Updating chart data with " + transcript.size() + " entries.");

        ArrayList<BarEntry> positiveValues = new ArrayList<>();
        ArrayList<BarEntry> neutralValues = new ArrayList<>();
        ArrayList<BarEntry> negativeValues = new ArrayList<>();

        for (int i = 0; i < transcript.size(); i++) {
            TranscriptEntry entry = transcript.get(i);
            float negVal = 0f, neuVal = 0f, posVal = 0f;
            if (entry.getSentimentScore() != null) {
                negVal = entry.getSentimentScore().getNegative();
                neuVal = entry.getSentimentScore().getNeutral();
                posVal = entry.getSentimentScore().getPositive();
            }
            negativeValues.add(new BarEntry(i, negVal));
            neutralValues.add(new BarEntry(i, neuVal));
            positiveValues.add(new BarEntry(i, posVal));
        }

        BarDataSet negativeSet = new BarDataSet(negativeValues, "Negative");
        negativeSet.setColor(Color.parseColor("#F44336"));
        negativeSet.setDrawValues(false);

        BarDataSet neutralSet = new BarDataSet(neutralValues, "Neutral");
        neutralSet.setColor(Color.parseColor("#9E9E9E"));
        neutralSet.setDrawValues(false);

        BarDataSet positiveSet = new BarDataSet(positiveValues, "Positive");
        positiveSet.setColor(Color.parseColor("#4CAF50"));
        positiveSet.setDrawValues(false);

        ArrayList<IBarDataSet> dataSets = new ArrayList<>();
        dataSets.add(negativeSet);
        dataSets.add(neutralSet);
        dataSets.add(positiveSet);

        BarData data = new BarData(dataSets);
        data.setBarWidth(BAR_WIDTH);

        chart.setData(data);

        int groupCount = transcript.size();
        if (groupCount > 0) {
            chart.getXAxis().setAxisMinimum(-0.5f);
            chart.getXAxis().setAxisMaximum(groupCount - 0.5f + 0.5f);

            TimeAxisValueFormatter formatter = new TimeAxisValueFormatter(transcript);
            chart.getXAxis().setValueFormatter(formatter);

            chart.getXAxis().setCenterAxisLabels(true);

            chart.groupBars(0f, GROUP_SPACE, BAR_SPACE);

            int maxLabels = Math.min(groupCount, Math.max(5, groupCount / 3));
            chart.getXAxis().setLabelCount(maxLabels, false);
        }


        chart.notifyDataSetChanged();
        chart.invalidate();
    }


    public static void applyInitialZoom(BarChart chart, float desiredVisibleGroups) {
        if (chart == null || chart.getData() == null || chart.getData().getEntryCount() == 0 || desiredVisibleGroups <= 0) {
            Log.w(TAG, "Cannot apply initial zoom: Chart/Data invalid or desiredVisibleGroups <= 0.");
            if(chart != null) {
                chart.fitScreen();
                if(chart.getData() == null || chart.getData().getEntryCount() == 0) {
                    chart.getXAxis().setAxisMinimum(0f);
                    chart.getXAxis().setAxisMaximum(0f);
                }
                chart.invalidate();
            }
            return;
        }

        int groupCount = chart.getBarData().getDataSetByIndex(0).getEntryCount();
        chart.fitScreen(); // Reset zoom/pan FIRST

        if (groupCount <= desiredVisibleGroups) {
            chart.moveViewToX(-0.5f);
        } else {
            float scaleX = (float) groupCount / (desiredVisibleGroups - 0.75f);
            chart.zoom(scaleX, 1f, 0f, 0f);
            chart.moveViewToX(-0.5f);
        }

        chart.invalidate();
    }

    private static float parseTimeToSeconds(String timeStr) {
        try {
            if (timeStr == null || timeStr.isEmpty()) return -1f;
            String[] parts = timeStr.split(":");
            if (parts.length == 3) { // HH:mm:ss.s
                return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Float.parseFloat(parts[2]);
            } else if (parts.length == 2) { // mm:ss.s
                return Integer.parseInt(parts[0]) * 60 + Float.parseFloat(parts[1]);
            } else {
                return Float.parseFloat(timeStr);
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            Log.w(TAG, "Error parsing time string: " + timeStr, e);
            return -1f;
        }
    }

    private static String formatSecondsToMmSs(float totalSeconds) {
        if (totalSeconds < 0) return "--:--";
        int minutes = (int) (totalSeconds / 60);
        int seconds = (int) (totalSeconds % 60);
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
    }

    private static class TimeAxisValueFormatter extends ValueFormatter {
        private final List<TranscriptEntry> transcript;
        TimeAxisValueFormatter(List<TranscriptEntry> transcript) {
            this.transcript = transcript != null ? transcript : new ArrayList<>();
        }
        @Override
        public String getFormattedValue(float value) {
            int index = Math.round(value);
            if (index >= 0 && index < transcript.size()) {
                TranscriptEntry entry = transcript.get(index);
                String timeStr = entry.getPatientSentenceTime();
                if (timeStr != null && !timeStr.isEmpty()) {
                    float seconds = parseTimeToSeconds(timeStr);
                    if (seconds >= 0) {
                        return formatSecondsToMmSs(seconds);
                    }
                }
            }
            return "";
        }
    }
}
