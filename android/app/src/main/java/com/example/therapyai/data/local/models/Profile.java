package com.example.therapyai.data.local.models;

import java.util.List;


public class Profile {

    private String id;      // email? ID?
    private String name;
    private int age;
    private String nationalId;
    private String pictureUrl;
    private List<String> dataEntryIds;

    private int position;

    public Profile(String id,
                   String name,
                   int age,
                   String nationalId,
                   String pictureUrl,
                   List<String> dataEntryIds
    ) {
        this.id = id;
        this.name = name;
        this.age = age;
        this.nationalId = nationalId;
        this.pictureUrl = pictureUrl;
        this.dataEntryIds = dataEntryIds;

    }


    public String getId() { return id; }
    public String getName() { return name; }
    public int getAge() { return age; }
    public String getNationalId() { return nationalId; }


    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setAge(int age) { this.age = age; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }


    public List<String> getDataEntryIds() {
        return dataEntryIds;
    }

    public void setDataEntryIds(List<String> dataEntryIds) {
        this.dataEntryIds = dataEntryIds;
    }

    public String getPictureUrl() {
        return pictureUrl;
    }

    public void setPictureUrl(String pictureUrl) {
        this.pictureUrl = pictureUrl;
    }

    public int getPosition() {
        return position;
    }
    public void setPosition(int position) {
        this.position = position;
    }
}
