package com.example.therapyai.ui.browse;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.therapyai.R;
import com.example.therapyai.data.local.SessionManager;
import com.example.therapyai.data.remote.models.ProcessedDataEntryResponse;
import com.example.therapyai.ui.adapters.ProcessedDataAdapter;
import com.example.therapyai.ui.viewmodels.InboxViewModel;

import java.util.ArrayList;

public class InboxActivity extends AppCompatActivity {
    private InboxViewModel viewModel;
    private ProcessedDataAdapter adapter;
    private RecyclerView recyclerView;
    private SwipeRefreshLayout swipeRefreshLayout;
    private TextView emptyStateTextView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_inbox);

        // --- Security Check ---
        SessionManager.UserType userType = SessionManager.getInstance().getUserType();
        if (userType != SessionManager.UserType.THERAPIST) {
            Toast.makeText(this, "Access Denied. This feature is for therapists only.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        // --- End Security Check ---

        Toolbar toolbar = findViewById(R.id.toolbar);
        recyclerView = findViewById(R.id.recyclerView);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        emptyStateTextView = findViewById(R.id.emptyStateTextView);

        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle("Inbox");

        viewModel = new ViewModelProvider(this).get(InboxViewModel.class);

        adapter = new ProcessedDataAdapter(new ArrayList<>(), this::onItemClick);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        swipeRefreshLayout.setOnRefreshListener(() -> {
            viewModel.refreshData();
        });

        viewModel.getPendingData().observe(this, dataEntries -> {
            swipeRefreshLayout.setRefreshing(false);

            if (dataEntries != null && !dataEntries.isEmpty()) {
                adapter.updateData(dataEntries);
                recyclerView.setVisibility(View.VISIBLE);
                emptyStateTextView.setVisibility(View.GONE);
            } else {
                recyclerView.setVisibility(View.GONE);
                emptyStateTextView.setVisibility(View.VISIBLE);
            }
        });

        handleNotificationIntent();
    }

    private void onItemClick(ProcessedDataEntryResponse data) {
        Intent intent = new Intent(this, ProcessedDataDetailActivity.class);
        intent.putExtra("data_id", data.getId());
        startActivity(intent);
    }

    private void handleNotificationIntent() { // TODO: unused for now as we go straight to ProcessedDataDetailActivity from notificationrepo
        String dataId = getIntent().getStringExtra("data_id");
        String source = getIntent().getStringExtra("notification_source");

        if (dataId != null && "SESSION_READY".equals(source)) {
            Intent intent = new Intent(this, ProcessedDataDetailActivity.class);
            intent.putExtra("data_id", dataId);
            startActivity(intent);
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}