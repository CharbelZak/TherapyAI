package com.example.therapyai.data.remote.models;

import java.util.List;

public class ProfileResponse {
    private String id;
    private String name;
    private int age;
    private String nationalId;
    private String pictureUrl;
    private List<String> dataEntryIds;

    // Getters
    public String getId() { return id; }
    public String getName() { return name; }
    public int getAge() { return age; }
    public String getNationalId() { return nationalId; }
    public String getPictureUrl() { return pictureUrl; }
    public List<String> getDataEntryIds() { return dataEntryIds; }

    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setAge(int age) { this.age = age; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public void setPictureUrl(String pictureUrl) { this.pictureUrl = pictureUrl; }
    public void setDataEntryIds(List<String> dataEntryIds) { this.dataEntryIds = dataEntryIds; }
}