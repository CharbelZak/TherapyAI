package com.example.therapyai.ui.welcome;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.StatsItem;
import com.google.android.material.button.MaterialButton;
import com.tbuonomo.viewpagerdotsindicator.DotsIndicator;

import java.util.ArrayList;
import java.util.List;

public class WelcomeActivity extends AppCompatActivity {
    private RecyclerView statsRecyclerView;
    private List<StatsItem> statsItems;

    private ViewPager2 statsViewPager;
    private StatsPagerAdapter statsPagerAdapter;

    private DotsIndicator dotsIndicator;
    private TextView moreAbout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);

        // Initialize views
        statsViewPager = findViewById(R.id.statsViewPager);
        MaterialButton loginButton = findViewById(R.id.loginButton);
//        MaterialButton signUpButton = findViewById(R.id.signUpButton);

        // Setup ViewPager2
        setupStatsViewPager();

        dotsIndicator = findViewById(R.id.dotsIndicator);
        dotsIndicator.attachTo(statsViewPager);


        // Setup click listeners
        loginButton.setOnClickListener(v -> startActivity(new Intent(this, LoginActivity.class)));
//        signUpButton.setOnClickListener(v -> startActivity(new Intent(this, SignUpActivity.class)));

        moreAbout = findViewById(R.id.moreAboutSpanish);

        // Set a click listener
        moreAbout.setOnClickListener(v -> {
            String url = "https://ba-sfaradi.co.il/";
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(android.net.Uri.parse(url));
            startActivity(intent);
        });

    }

    private void setupStatsViewPager() {
        List<StatsItem> statsItems = new ArrayList<>();

        // Add your stats
        statsItems.add(new StatsItem("Better Experience", "Fast & Easy Session Documentation",R.drawable.appreciate));
        statsItems.add(new StatsItem("Productive Sessions", "Better, Uninterrupted Sessions", R.drawable.knowledge));
        statsItems.add(new StatsItem("Quality Analytics", "Providing Data Driven AI Solutions", R.drawable.projections));
        statsItems.add(new StatsItem("Effortless Tracking", "Track Your Progress", R.drawable.undraw_slider));

        statsPagerAdapter = new StatsPagerAdapter(statsItems);
        statsViewPager.setAdapter(statsPagerAdapter);
    }
}
