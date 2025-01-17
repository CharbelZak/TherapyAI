package com.example.therapyai.data.local.models;

public class SearchItem {
    public static final int TYPE_HEADER_PROFILES = 0;
    public static final int TYPE_PROFILE         = 1;
    public static final int TYPE_HEADER_SESSIONS = 2;
    public static final int TYPE_SESSION         = 3;

    private int viewType;

    // Optional flags / data
    private boolean showProgress;
    private Profile profile;
    private DataEntry dataEntry;
    private String headerTitle;

    // Constructor for a header
    public SearchItem(int viewType, String headerTitle, boolean showProgress) {
        this.viewType = viewType;
        this.headerTitle = headerTitle;
        this.showProgress = showProgress;
    }

    // Constructor for a profile
    public SearchItem(Profile profile) {
        this.viewType = TYPE_PROFILE;
        this.profile = profile;
    }

    // Constructor for a data entry (session)
    public SearchItem(DataEntry dataEntry) {
        this.viewType = TYPE_SESSION;
        this.dataEntry = dataEntry;
    }

    // Getters
    public int getViewType() {
        return viewType;
    }

    public boolean isShowProgress() {
        return showProgress;
    }

    public Profile getProfile() {
        return profile;
    }

    public DataEntry getDataEntry() {
        return dataEntry;
    }

    public String getHeaderTitle() {
        return headerTitle;
    }

    // For updating progress in a header
    public void setShowProgress(boolean show) {
        this.showProgress = show;
    }
}
