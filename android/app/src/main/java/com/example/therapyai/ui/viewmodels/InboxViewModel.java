package com.example.therapyai.ui.viewmodels;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import com.example.therapyai.data.remote.models.ProcessedDataEntryResponse;
import com.example.therapyai.data.repository.ProcessedDataRepository;

import java.util.List;

public class InboxViewModel extends ViewModel {
    private final ProcessedDataRepository repository;

    public InboxViewModel() {
        repository = ProcessedDataRepository.getInstance();
    }

    public LiveData<List<ProcessedDataEntryResponse>> getPendingData() {
        return repository.getPendingData();
    }

    public void refreshData() {
        repository.refreshPendingData();
    }
}