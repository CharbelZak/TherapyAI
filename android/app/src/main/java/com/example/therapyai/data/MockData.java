package com.example.therapyai.data;

import com.example.therapyai.data.local.models.DataEntry;
import com.example.therapyai.data.local.models.Profile;

import java.util.ArrayList;
import java.util.List;

//TODO: MODULE FOR MOCKING, DELETE OR EXCLUDE LATER
public class MockData {
    private static MockData instance;

    private List<Profile> allProfiles = new ArrayList<>();
    private List<DataEntry> allDataEntries = new ArrayList<>();

    private MockData() {
        // Initialize some sample profiles
        Profile p1 = new Profile("profile1", "Alice", 30, "ID-123", "f1", "f2", "f3", "f4");
        Profile p2 = new Profile("profile2", "Bob", 40, "ID-456", "f1", "f2", "f3", "f4");
        Profile p3 = new Profile("profile3", "Carol", 22, "ID-789", "f1", "f2", "f3", "f4");

        allProfiles.add(p1);
        allProfiles.add(p2);
        allProfiles.add(p3);

        // Initialize some data entries (some have profileId, some do not)
        DataEntry d1 = new DataEntry("entry1", "Heart Rate Data", "Details about HR", "Some notes", "profile1");
        DataEntry d2 = new DataEntry("entry2", "Blood Pressure", "120/80 summary", "Took 3 times a day", "profile1");
        DataEntry d3 = new DataEntry("entry3", "General Checkup", "Annual physical results", "All normal", "profile2");
        DataEntry d4 = new DataEntry("entry4", "Standalone Entry", "No associated user", "Extra notes", null);

        allDataEntries.add(d1);
        allDataEntries.add(d2);
        allDataEntries.add(d3);
        allDataEntries.add(d4);
    }

    public static MockData getInstance() {
        if (instance == null) {
            instance = new MockData();
        }
        return instance;
    }

    public List<Profile> getAllProfiles() {
        return allProfiles;
    }

    public List<DataEntry> getAllDataEntries() {
        return allDataEntries;
    }

    // Simulate search across both profiles and data entries
    public List<Object> searchAll(String query) {
        List<Object> results = new ArrayList<>();
        String lowerQ = query.toLowerCase();

        // Search profiles
        for (Profile p : allProfiles) {
            if (p.getName().toLowerCase().contains(lowerQ) || p.getNationalId().toLowerCase().contains(lowerQ)) {
                results.add(p);
            }
        }

        // Search data entries
        for (DataEntry d : allDataEntries) {
            if (d.getTitle().toLowerCase().contains(lowerQ) || d.getSummary().toLowerCase().contains(lowerQ)) {
                results.add(d);
            }
        }

        return results;
    }

    // Get all data entries for a particular profile
    public List<DataEntry> getDataEntriesForProfile(String profileId) {
        List<DataEntry> filtered = new ArrayList<>();
        for (DataEntry d : allDataEntries) {
            if (d.getProfileId() != null && d.getProfileId().equals(profileId)) {
                filtered.add(d);
            }
        }
        return filtered;
    }

    // Get profile by ID (null if not found)
    public Profile getProfileById(String profileId) {
        for (Profile p : allProfiles) {
            if (p.getId().equals(profileId)) {
                return p;
            }
        }
        return null;
    }

    // Get data entry by ID (null if not found)
    public DataEntry getDataEntryById(String dataEntryId) {
        for (DataEntry d : allDataEntries) {
            if (d.getId().equals(dataEntryId)) {
                return d;
            }
        }
        return null;
    }
}
