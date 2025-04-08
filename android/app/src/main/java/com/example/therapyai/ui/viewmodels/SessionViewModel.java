package com.example.therapyai.ui.viewmodels;
import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.therapyai.data.local.models.SessionDetail;
import com.example.therapyai.data.repository.SearchRepository;
import com.example.therapyai.util.Event; // Simple Event wrapper class

public class SessionViewModel extends AndroidViewModel {

    private final SearchRepository searchRepository;

    private final MutableLiveData<SessionDetail> _sessionDetail = new MutableLiveData<>();
    public final LiveData<SessionDetail> sessionDetail = _sessionDetail;

    private final MutableLiveData<Boolean> _isLoading = new MutableLiveData<>(false);
    public final LiveData<Boolean> isLoading = _isLoading;

    private final MutableLiveData<String> _error = new MutableLiveData<>();
    // FIX: Make the getter public
    public final LiveData<String> getError() { return _error; } // <--- Ensure this line is public

    private final MutableLiveData<Event<Boolean>> _navigateToTranscriptEvent = new MutableLiveData<>();
    public LiveData<Event<Boolean>> getNavigateToTranscriptEvent() { return _navigateToTranscriptEvent; }

    private final MutableLiveData<Integer> _transcriptScrollPosition = new MutableLiveData<>(0);
    public LiveData<Integer> getTranscriptScrollPosition() { return _transcriptScrollPosition; }


    public SessionViewModel(@NonNull Application application) {
        super(application);
        searchRepository = SearchRepository.getInstance();
    }

    public void fetchSessionDetails(String sessionId) {
        if (Boolean.TRUE.equals(_isLoading.getValue())) {
            return;
        }
        _isLoading.setValue(true);
        _error.setValue(null);

        searchRepository.getSessionDetails(sessionId, new SearchRepository.SessionDetailCallback() {
            @Override
            public void onSessionDetailFound(SessionDetail detail) {
                _sessionDetail.postValue(detail);
                _isLoading.postValue(false);
            }

            @Override
            public void onError(String errorMsg) {
                _error.postValue(errorMsg);
                _isLoading.postValue(false);
            }
        });
    }

    public void requestNavigateToTranscript() {
        _navigateToTranscriptEvent.setValue(new Event<>(true));
    }

    public void setTranscriptScrollPosition(int position) {
        if (_transcriptScrollPosition.getValue() == null || !_transcriptScrollPosition.getValue().equals(position)) {
            _transcriptScrollPosition.postValue(position);
        }
    }

    public LiveData<SessionDetail> getSessionDetail() {
        return sessionDetail;
    }
}