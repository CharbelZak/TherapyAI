package com.example.therapyai.data.repository;

import com.example.therapyai.data.local.models.Recording;
import com.example.therapyai.data.remote.CloudMediaService;

public class MediaRepository {

    private static MediaRepository instance;
    private CloudMediaService cloudMediaService;

    private MediaRepository() {
        cloudMediaService = new CloudMediaService();
    }

    public static MediaRepository getInstance() {
        if (instance == null) {
            instance = new MediaRepository();
        }
        return instance;
    }

    public Recording uploadRecording(String localPath) {
        return cloudMediaService.uploadRecording(localPath);
    }

    public String downloadMedia(String remoteUrl) {
        return cloudMediaService.downloadMedia(remoteUrl);
    }
}

