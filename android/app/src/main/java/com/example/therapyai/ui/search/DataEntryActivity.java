package com.example.therapyai.ui.search;


import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.therapyai.R;
import com.example.therapyai.data.AudioGraphPoint;
import com.example.therapyai.data.MockData;
import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.DataEntryMetadata;
import com.example.therapyai.data.local.models.Profile;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.Description;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.listener.ChartTouchListener;
import com.github.mikephil.charting.listener.OnChartGestureListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class DataEntryActivity extends AppCompatActivity {

    private LinearLayout llOwnerProfileCard;
    private ImageView ivProfilePic;
    private TextView tvProfileName, tvProfileExtra;
    private TextView tvDataEntryTitle, tvDataEntryDescription;
    private LineChart lineChart;
    private Button btnPlayPause;

    private MediaPlayer mediaPlayer;

    private String dataEntryId;
    private String profileId; // so we know whose entry this is

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_data_entry);

        // Get references
        llOwnerProfileCard = findViewById(R.id.llOwnerProfileCard);
        ivProfilePic = findViewById(R.id.ivProfilePic);
        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileExtra = findViewById(R.id.tvProfileExtra);
        tvDataEntryTitle = findViewById(R.id.tvDataEntryTitle);
        tvDataEntryDescription = findViewById(R.id.tvDataEntryDescription);
        lineChart = findViewById(R.id.lineChart);
        btnPlayPause = findViewById(R.id.btnPlayPause);

        // Retrieve IDs from Intent
        dataEntryId = getIntent().getStringExtra("DATA_ENTRY_ID");
        profileId = getIntent().getStringExtra("PROFILE_ID");  // might be optional

        setupProfileCardClick();
        setupPlayPause();
        setupChartTouchListener();

        // Load data entry
        fetchDataEntry(dataEntryId);
    }

    private void fetchDataEntry(String entryId) {
        // Example of an async load
        new Thread(() -> {
            try {
                Thread.sleep(1000); // simulate network

                // Fake minimal dataEntry + metadata
                DataEntry dataEntry = new DataEntry(
                        entryId,
                        "somename",
                        "somePatientId",
                        "someTherapistId",
                        "Fake Title " + entryId,
                        "Fake Description for " + entryId,
                        "2021-09-01",
                        "https://example.com/dataEntry.png"
                );

                DataEntryMetadata metadata = new DataEntryMetadata();
                metadata.setDataEntryId(entryId);
                metadata.setNotes("Some notes about the data entry...");
                metadata.setSummary("A summary of the entry...");
                metadata.setAudioUrl("https://example.com/audio/sample.mp3");
                // set some random graph data
                List<AudioGraphPoint> graphData = new ArrayList<>();
                graphData.add(new AudioGraphPoint(0.0, 1.1));
                graphData.add(new AudioGraphPoint(1.0, 2.3));
                graphData.add(new AudioGraphPoint(2.0, 1.8));
                metadata.setGraphData(graphData);

                // In a real scenario, also fetch partial profile info for the “owner card”
                Profile partialProfile = new Profile(profileId, "Jane Doe", 28, "",
                        "https://example.com/profile.jpg",
                        new ArrayList<>());

                runOnUiThread(() -> {
                    updateUiWithDataEntry(dataEntry, metadata, partialProfile);
                });
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void updateUiWithDataEntry(DataEntry entry, DataEntryMetadata metadata, Profile profile) {
        // Update DataEntry UI
        tvDataEntryTitle.setText(entry.getTitle());
        tvDataEntryDescription.setText(entry.getDescription());

        // Owner card
        tvProfileName.setText(profile.getName());
        tvProfileExtra.setText("Age: " + profile.getAge());
        // Glide.with(this).load(profile.getPictureUrl()).into(ivProfilePic);

        // Prepare the audio (only now!)
        prepareMediaPlayer(metadata.getAudioUrl());

        // Populate the graph
        displayChart(metadata.getGraphData());
    }

    private void displayChart(List<AudioGraphPoint> graphData) {
        if (graphData == null || graphData.isEmpty()) return;

        List<Entry> entries = new ArrayList<>();
        for (AudioGraphPoint point : graphData) {
            entries.add(new Entry((float) point.getTimestamp(), (float) point.getValue()));
        }

        LineDataSet dataSet = new LineDataSet(entries, "Session Data");
        dataSet.setColor(Color.BLUE);
        dataSet.setLineWidth(2f);

        Description desc = new Description();
        desc.setText("Data vs Time");
        lineChart.setDescription(desc);

        LineData lineData = new LineData(dataSet);
        lineChart.setData(lineData);
        lineChart.invalidate();

    }

    private void setupChartTouchListener() {
        /*
         * With MPAndroidChart, you can use the setOnChartValueSelectedListener for actual points.
         * Or you can use OnChartGestureListener for capturing gestures anywhere on the chart.
         * Below is a simplified approach if you only want to jump to a specific data point.
         * In a real scenario, you'd probably use getEntryForHighlight or something similar.
         */

//        lineChart.setOnChartValueSelectedListener(new com.github.mikephil.charting.listener.OnChartValueSelectedListener() {
//            @Override
//            public void onValueSelected(Entry e, com.github.mikephil.charting.highlight.Highlight h) {
//                // e.getX() -> the x value (timestamp)
//                // e.getY() -> the y value
//                float selectedTimestamp = e.getX();
//                jumpToAudioTimestamp(selectedTimestamp);
//            }
//
//            @Override
//            public void onNothingSelected() { }
//        });

        lineChart.setOnChartGestureListener(new OnChartGestureListener() {
            @Override
            public void onChartGestureStart(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) { }

            @Override
            public void onChartGestureEnd(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) { }

            @Override
            public void onChartLongPressed(MotionEvent me) { }

            @Override
            public void onChartDoubleTapped(MotionEvent me) { }

            @Override
            public void onChartSingleTapped(MotionEvent me) {
                // Convert the point from screen pixels to chart x/y
                Highlight h = lineChart.getHighlightByTouchPoint(me.getX(), me.getY());
                if (h != null) {
                    float tappedX = h.getX();
                    jumpToAudioTimestamp(tappedX);
                }
            }

            @Override
            public void onChartFling(MotionEvent me1, MotionEvent me2, float velocityX, float velocityY) { }

            @Override
            public void onChartScale(MotionEvent me, float scaleX, float scaleY) { }

            @Override
            public void onChartTranslate(MotionEvent me, float dX, float dY) { }
        });
    }

    private void jumpToAudioTimestamp(float timestampInSeconds) {
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            // Convert to milliseconds
            int positionMs = (int) (timestampInSeconds * 1000);
            // Make sure the position is within the duration
            if (positionMs < mediaPlayer.getDuration()) {
                mediaPlayer.seekTo(positionMs);
            }
        }
    }

    private void prepareMediaPlayer(String audioUrl) {
        mediaPlayer = new MediaPlayer();
        try {
            mediaPlayer.setDataSource(audioUrl);
            mediaPlayer.prepareAsync();
            mediaPlayer.setOnPreparedListener(mp -> {
                // You can auto-play or do nothing
            });
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void setupPlayPause() {
        btnPlayPause.setOnClickListener(v -> {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.pause();
                } else {
                    mediaPlayer.start();
                }
            }
        });
    }

    private void setupProfileCardClick() {
        llOwnerProfileCard.setOnClickListener(v -> {
            // If user taps the top mini profile card, go to ProfileActivity
            if (profileId != null) {
                Intent intent = new Intent(DataEntryActivity.this, ProfileActivity.class);
                intent.putExtra("PROFILE_ID", profileId);
                startActivity(intent);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}


